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
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.MissingResourceException;
import java.util.Objects;
import java.util.ResourceBundle;
import java.util.ServiceLoader;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * On the module path, loads bundles through the {@link AssociativeResourceBundleProvider} that a module declares as
 * a service with {@code provides dev.javai18n.core.AssociativeResourceBundleProvider with ...}, without the JDK's
 * per-base-name provider interfaces, {@code uses} declarations or a {@link GetResourceBundleCallback}.
 *
 * <p>A module's provider answers for the base names in that module's packages. For each candidate locale, from the
 * most specific to the root locale, it reads the bundle for exactly that locale, and the bundles found are chained
 * from the root locale up, as ResourceBundle.getBundle chains them. Bundles are cached until {@link #clearCache()}.
 * </p>
 *
 * <p>PROTOTYPE: package-private, to answer whether the approach works before it becomes public API.</p>
 */
final class ModuleBundleLookup
{
    /**
     * The control whose candidate locales define a locale's parent locales, without a fallback locale.
     */
    private static final ResourceBundle.Control CANDIDATES =
            ResourceBundle.Control.getNoFallbackControl(ResourceBundle.Control.FORMAT_DEFAULT);

    /**
     * For each module layer, the provider each module declares.
     */
    private static final Map<ModuleLayer, Map<Module, AssociativeResourceBundleProvider>> BY_LAYER =
            new ConcurrentHashMap<>();

    /**
     * For each class loader, the provider for each package of the modules that declare one.
     */
    private static final Map<ClassLoader, Map<String, AssociativeResourceBundleProvider>> BY_LOADER =
            new ConcurrentHashMap<>();

    /**
     * The bundles loaded, by provider, base name and requested locale.
     */
    private static final Map<List<Object>, ResourceBundle> BUNDLES = new ConcurrentHashMap<>();

    private ModuleBundleLookup()
    {
    }

    /**
     * Return the provider that a module declares as a service, if it declares one.
     *
     * @param module The module.
     * @return The provider, or null.
     */
    static AssociativeResourceBundleProvider providerFor(Module module)
    {
        ModuleLayer layer = module.getLayer();
        if (null == layer) return null;
        Map<Module, AssociativeResourceBundleProvider> providers = BY_LAYER.get(layer);
        if (null == providers)
        {
            // Not computeIfAbsent: creating a provider could itself look a bundle up.
            providers = providersIn(layer);
            BY_LAYER.putIfAbsent(layer, providers);
        }
        return providers.get(module);
    }

    /**
     * Return the provider for the module that contains a package, among the modules whose providers a class loader
     * can see.
     *
     * @param packageName The package.
     * @param loader The class loader.
     * @return The provider, or null.
     */
    static AssociativeResourceBundleProvider providerFor(String packageName, ClassLoader loader)
    {
        Map<String, AssociativeResourceBundleProvider> packages = BY_LOADER.get(loader);
        if (null == packages)
        {
            packages = packagesFor(loader);
            BY_LOADER.putIfAbsent(loader, packages);
        }
        return packages.get(packageName);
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
        List<Object> key = List.of(provider, baseName, locale);
        ResourceBundle cached = BUNDLES.get(key);
        if (null != cached) return cached;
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
            throw new MissingResourceException("No bundle for " + baseName + " in locale " + locale
                    + " from the provider of module " + provider.getClass().getModule().getName(), baseName, "");
        }
        ResourceBundle previous = BUNDLES.putIfAbsent(key, chain);
        return (null != previous) ? previous : chain;
    }

    /**
     * Forget the bundles loaded, so that they are read again.
     */
    static void clearCache()
    {
        BUNDLES.clear();
    }

    private static Map<Module, AssociativeResourceBundleProvider> providersIn(ModuleLayer layer)
    {
        Map<Module, AssociativeResourceBundleProvider> providers = new HashMap<>();
        for (AssociativeResourceBundleProvider provider
                : ServiceLoader.load(layer, AssociativeResourceBundleProvider.class))
        {
            providers.putIfAbsent(provider.getClass().getModule(), provider);
        }
        return providers;
    }

    private static Map<String, AssociativeResourceBundleProvider> packagesFor(ClassLoader loader)
    {
        Map<String, AssociativeResourceBundleProvider> packages = new HashMap<>();
        for (AssociativeResourceBundleProvider provider
                : ServiceLoader.load(AssociativeResourceBundleProvider.class, loader))
        {
            Module module = provider.getClass().getModule();
            if (!module.isNamed()) continue;
            for (String packageName : module.getPackages())
            {
                packages.putIfAbsent(packageName, provider);
            }
        }
        return packages;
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
