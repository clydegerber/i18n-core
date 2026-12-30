/*
 * Copyright 2026 Clyde Gerber
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package dev.javai18n.core;

import java.util.Collections;
import java.util.Enumeration;
import java.util.List;
import java.util.Locale;
import java.util.MissingResourceException;
import java.util.Objects;
import java.util.Optional;
import java.util.ResourceBundle;
import java.util.ServiceLoader;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * On the module path, loads bundles through the {@link AssociativeResourceBundleProvider} that a module declares as
 * a service with {@code provides dev.javai18n.core.AssociativeResourceBundleProvider with ...}, without the JDK's
 * per-base-name provider interfaces or {@code uses} declarations.
 *
 * <p>A module's provider answers for the base names in that module's packages. For each candidate locale, from the
 * most specific to the root locale, it reads the bundle for exactly that locale, and the bundles found are chained
 * from the root locale up, as ResourceBundle.getBundle chains them. Each provider caches the bundles it loads for
 * the time its {@link AssociativeResourceBundleProvider#getTimeToLive(String, Locale)} gives, or until
 * {@link #clearCache()}.</p>
 *
 * <p>A class in an unnamed module, on the class path while this library is on the module path, gets a provider of
 * its own that loads its bundles from its class loader with the class path's control.</p>
 *
 * <p>There is one instance of each provider class, kept with that class, and the provider for a Localizable class is
 * kept with that class, both in a ClassValue. Nothing here holds a provider, or so its class loader, strongly, so an
 * application server can unload an application whose module declares a provider.</p>
 */
final class ModuleBundleLookup
{
    /**
     * The control whose candidate locales define a locale's parent locales, without a fallback locale.
     */
    private static final ResourceBundle.Control CANDIDATES =
            ResourceBundle.Control.getNoFallbackControl(ResourceBundle.Control.FORMAT_DEFAULT);

    /**
     * The one instance of each provider class, so that every lookup through a provider shares its cache.
     */
    private static final ClassValue<AssociativeResourceBundleProvider> INSTANCES = new ClassValue<>()
    {
        @Override
        protected AssociativeResourceBundleProvider computeValue(Class<?> type)
        {
            return ServiceLoader.load(type.getModule().getLayer(), AssociativeResourceBundleProvider.class).stream()
                    .filter(provider -> provider.type() == type)
                    .findFirst()
                    .map(ServiceLoader.Provider::get)
                    .orElseThrow();
        }
    };

    /**
     * The provider that each class's module declares as a service, if it declares one.
     */
    private static final ClassValue<Optional<AssociativeResourceBundleProvider>> BY_CLASS = new ClassValue<>()
    {
        @Override
        protected Optional<AssociativeResourceBundleProvider> computeValue(Class<?> clazz)
        {
            Module module = clazz.getModule();
            if (!module.isNamed())
            {
                // A class on the class path while this library is on the module path: load its bundles from its
                // class loader with the control the class path uses.
                ClassLoader loader = clazz.getClassLoader();
                return (null == loader) ? Optional.empty()
                        : Optional.of(new ControlProvider(AssociativeResourceBundleControlProvider.CONTROL, loader));
            }
            ModuleLayer layer = module.getLayer();
            if (null == layer) return Optional.empty();
            return ServiceLoader.load(layer, AssociativeResourceBundleProvider.class).stream()
                    .filter(provider -> provider.type().getModule() == module)
                    .findFirst()
                    .map(provider -> INSTANCES.get(provider.type()));
        }
    };

    /**
     * The providers that have cached bundles, weakly held, so that {@link #clearCache()} can reach their caches.
     */
    private static final Set<AssociativeResourceBundleProvider> PROVIDERS =
            Collections.synchronizedSet(Collections.newSetFromMap(new WeakHashMap<>()));

    private ModuleBundleLookup()
    {
    }

    /**
     * Return the provider that a class's module declares as a service, if it declares one.
     *
     * @param clazz The class.
     * @return The provider, or null.
     */
    static AssociativeResourceBundleProvider providerFor(Class<?> clazz)
    {
        return BY_CLASS.get(clazz).orElse(null);
    }

    /**
     * Return the provider for the module that contains a package, among the providers a class loader can see.
     * The caller keeps the result for as long as it keeps the class loader.
     *
     * @param packageName The package.
     * @param loader The class loader.
     * @return The provider, or null.
     */
    static AssociativeResourceBundleProvider providerFor(String packageName, ClassLoader loader)
    {
        return ServiceLoader.load(AssociativeResourceBundleProvider.class, loader).stream()
                .filter(provider ->
                {
                    Module module = provider.type().getModule();
                    return module.isNamed() && module.getPackages().contains(packageName);
                })
                .findFirst()
                .map(provider -> INSTANCES.get(provider.type()))
                .orElse(null);
    }

    /**
     * Return the bundle for a base name and locale from a provider, chained to the bundles of the locale's parent
     * locales, without falling back to another locale.
     *
     * @param provider The provider.
     * @param baseName The base name.
     * @param locale The locale.
     * @return The bundle for the most specific candidate locale that has one.
     * @throws MissingResourceException if there is no bundle for the locale or any of its parent locales.
     */
    static ResourceBundle getBundle(AssociativeResourceBundleProvider provider, String baseName, Locale locale)
    {
        List<Object> key = List.of(baseName, locale);
        Cached cached = provider.moduleBundles.get(key);
        if (null != cached && !cached.isExpired()) return cached.bundle();
        long timeToLive = provider.getTimeToLive(baseName, locale);
        List<Locale> candidates = CANDIDATES.getCandidateLocales(baseName, locale);
        ResourceBundle chain = null;
        for (int i = candidates.size() - 1; i >= 0; i--)
        {
            Locale candidate = candidates.get(i);
            ResourceBundle level = provider.getBundle(baseName, candidate);
            if (null != level) chain = new ChainedBundle(level, candidate, baseName, chain);
        }
        if (null == chain)
        {
            String message = "No bundle for " + baseName + " in locale " + locale;
            if (provider instanceof ControlProvider)
            {
                message += " from the " + provider;
            }
            else
            {
                String module = provider.getClass().getModule().getName();
                message += " from the provider of module " + module + ". If the bundle files exist, check that"
                        + " module " + module + " opens their package to dev.javai18n.core.";
            }
            throw new MissingResourceException(message, baseName, "");
        }
        if (ResourceBundle.Control.TTL_DONT_CACHE == timeToLive)
        {
            provider.moduleBundles.remove(key);
        }
        else
        {
            long expiresAt = (0 <= timeToLive) ? System.nanoTime() + timeToLive * 1_000_000L : Long.MAX_VALUE;
            provider.moduleBundles.put(key, new Cached(chain, expiresAt));
            PROVIDERS.add(provider);
        }
        return chain;
    }

    /**
     * Forget the bundles that every provider has cached, so that they are read again.
     */
    static void clearCache()
    {
        synchronized (PROVIDERS)
        {
            for (AssociativeResourceBundleProvider provider : PROVIDERS)
            {
                provider.moduleBundles.clear();
            }
        }
    }

    /**
     * Return the class of a bundle, or, for a bundle this class chained, the class of the bundle the provider
     * returned.
     *
     * @param bundle The bundle.
     * @return Its class.
     */
    static Class<?> bundleClass(ResourceBundle bundle)
    {
        return (bundle instanceof ChainedBundle chained) ? chained.level.getClass() : bundle.getClass();
    }

    /**
     * A cached bundle and the time, from {@link System#nanoTime()}, when it expires.
     *
     * @param bundle The bundle.
     * @param expiresAt When it expires, or {@link Long#MAX_VALUE} if it doesn't.
     */
    record Cached(ResourceBundle bundle, long expiresAt)
    {
        boolean isExpired()
        {
            return Long.MAX_VALUE != expiresAt && 0 <= System.nanoTime() - expiresAt;
        }
    }

    /**
     * A bundle for one locale, chained to the bundle of its parent locale. It wraps the bundle a provider returns,
     * because ResourceBundle.setParent can't be called on a bundle class this library doesn't define.
     */
    private static final class ChainedBundle extends ResourceBundle
    {
        private final ResourceBundle level;

        private final Locale locale;

        private final String baseName;

        ChainedBundle(ResourceBundle level, Locale locale, String baseName, ResourceBundle parent)
        {
            this.level = level;
            this.locale = locale;
            this.baseName = baseName;
            if (null != parent) setParent(parent);
        }

        @Override
        protected Object handleGetObject(String key)
        {
            Objects.requireNonNull(key);
            return level.containsKey(key) ? level.getObject(key) : null;
        }

        @Override
        protected Set<String> handleKeySet()
        {
            return level.keySet();
        }

        @Override
        public Enumeration<String> getKeys()
        {
            return Collections.enumeration(keySet());
        }

        @Override
        public Locale getLocale()
        {
            return locale;
        }

        @Override
        public String getBaseBundleName()
        {
            String name = level.getBaseBundleName();
            return (null != name) ? name : baseName;
        }
    }
}
