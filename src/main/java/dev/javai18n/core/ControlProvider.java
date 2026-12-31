/*
 * Copyright 2026 Clyde Gerber
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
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
import java.util.Map;
import java.util.MissingResourceException;
import java.util.Objects;
import java.util.ResourceBundle;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Loads bundles from a class loader with a control, for code in an unnamed module running on the class path while
 * this library is in a named module, running on the module path. A named module can't pass a control to
 * ResourceBundle.getBundle(), but it can call the control's methods itself, so these bundles are found and read as
 * on the class path.
 *
 * <p>For each candidate locale, from the most specific to the root locale, the bundle for exactly that locale is
 * read, and the bundles found are chained from the root locale up, as ResourceBundle.getBundle() chains them. They are
 * cached for the time the control's {@link ResourceBundle.Control#getTimeToLive(String, Locale)} gives, in a cache
 * of this instance's own, so they last as long as the class or object that the instance belongs to.</p>
 */
final class ControlProvider
{
    /**
     * The control whose candidate locales define a locale's parent locales, without a fallback locale.
     */
    private static final ResourceBundle.Control CANDIDATES =
            ResourceBundle.Control.getNoFallbackControl(ResourceBundle.Control.FORMAT_DEFAULT);

    /**
     * The instance for each class in an unnamed module whose bundles are loaded with this library's default control.
     */
    private static final ClassValue<ControlProvider> BY_CLASS = new ClassValue<>()
    {
        @Override
        protected ControlProvider computeValue(Class<?> clazz)
        {
            return new ControlProvider(AssociativeResourceBundleControlProvider.CONTROL, clazz.getClassLoader());
        }
    };

    private final AssociativeResourceBundleControl control;

    private final ClassLoader loader;

    /**
     * The bundles loaded, by base name and requested locale.
     */
    private final Map<List<Object>, Cached> bundles = new ConcurrentHashMap<>();

    /**
     * Construct a provider that loads bundles from a class loader with a control.
     *
     * @param control The control.
     * @param loader The class loader.
     */
    ControlProvider(AssociativeResourceBundleControl control, ClassLoader loader)
    {
        this.control = control;
        this.loader = loader;
    }

    /**
     * Return the instance for a class in an unnamed module, which loads from the class's class loader with this
     * library's default control.
     *
     * @param clazz The class.
     * @return The instance.
     */
    static ControlProvider forClass(Class<?> clazz)
    {
        return BY_CLASS.get(clazz);
    }

    /**
     * Return the bundle for a base name and locale, chained to the bundles of its parent locales.
     *
     * @param baseName The base name.
     * @param locale The locale.
     * @return The bundle.
     * @throws MissingResourceException if there is no bundle for the locale or any of its parent locales.
     */
    ResourceBundle getBundle(String baseName, Locale locale)
    {
        List<Object> key = List.of(baseName, locale);
        Cached cached = bundles.get(key);
        if (null != cached && !cached.isExpired()) return cached.bundle();
        long timeToLive = control.getTimeToLive(baseName, locale);
        List<Locale> candidates = CANDIDATES.getCandidateLocales(baseName, locale);
        ResourceBundle chain = null;
        for (int i = candidates.size() - 1; i >= 0; i--)
        {
            Locale candidate = candidates.get(i);
            ResourceBundle level = readLevel(baseName, candidate);
            if (null != level) chain = new ChainedBundle(level, candidate, baseName, chain);
        }
        if (null == chain)
        {
            throw new MissingResourceException("No bundle for " + baseName + " in locale " + locale
                    + " from the class loader " + loader, baseName, "");
        }
        if (ResourceBundle.Control.TTL_DONT_CACHE == timeToLive)
        {
            bundles.remove(key);
        }
        else
        {
            long expiresAt = (0 <= timeToLive) ? System.nanoTime() + timeToLive * 1_000_000L : Long.MAX_VALUE;
            bundles.put(key, new Cached(chain, expiresAt));
        }
        return chain;
    }

    /**
     * Return the bundle for exactly the given locale, in the first of the control's formats that has one, or null.
     *
     * @param baseName The base name.
     * @param locale The locale.
     * @return The bundle, or null.
     */
    private ResourceBundle readLevel(String baseName, Locale locale)
    {
        for (String format : control.getFormats(baseName))
        {
            try
            {
                ResourceBundle bundle = control.newBundle(baseName, locale, format, loader, false);
                if (null != bundle) return bundle;
            }
            catch (LinkageError | Exception e)
            {
                // As ResourceBundle.getBundle does, try the next format. A class whose name differs from the base
                // name only in case gives a NoClassDefFoundError on a file system that ignores case.
            }
        }
        return null;
    }

    /**
     * Return the class of the bundle that a bundle from this class wraps, or of the bundle itself, for the debug
     * dump of a {@link NestedResourceBundle}.
     *
     * @param bundle The bundle.
     * @return The class.
     */
    static Class<?> bundleClass(ResourceBundle bundle)
    {
        return (bundle instanceof ChainedBundle chained) ? chained.level.getClass() : bundle.getClass();
    }

    /**
     * A cached bundle and when it expires.
     *
     * @param bundle The bundle.
     * @param expiresAt When it expires, as a {@link System#nanoTime()} value, or {@link Long#MAX_VALUE} if it doesn't.
     */
    private record Cached(ResourceBundle bundle, long expiresAt)
    {
        boolean isExpired()
        {
            return Long.MAX_VALUE != expiresAt && 0 <= System.nanoTime() - expiresAt;
        }
    }

    /**
     * A bundle for one locale, chained to the bundle of its parent locale. It wraps the bundle the control returns,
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
