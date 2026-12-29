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

import java.util.Locale;
import java.util.MissingResourceException;
import java.util.ResourceBundle;
import java.util.function.Function;

/**
 * Applies a fallback locale, such as the one from {@link LocalizationSettings}, to bundles loaded with
 * ResourceBundle.getBundle, which falls back to the JVM's default locale itself, or to a Control's fallback locale.
 *
 * <p>On the module path a bundle is loaded without a Control, and on the class path a Control's fallback would
 * affect every caller that shares the JDK's bundle cache, so the fallback locale is applied to the bundles getBundle
 * returns instead. A bundle is used only if it was found for the requested locale or one of its parent locales;
 * failing that, for the fallback locale or one of its parent locales; and failing that, the base bundle. Whatever
 * locale getBundle fell back to therefore makes no difference to the result.</p>
 */
final class BundleFallback
{
    /**
     * The control whose candidate locales define a locale's parent locales, as ResourceBundle.getBundle uses them.
     */
    private static final ResourceBundle.Control CANDIDATES =
            ResourceBundle.Control.getNoFallbackControl(ResourceBundle.Control.FORMAT_DEFAULT);

    private BundleFallback()
    {
    }

    /**
     * Load the bundle for a base name in the requested locale, falling back to the given fallback locale rather than
     * to whatever locale ResourceBundle.getBundle falls back to.
     *
     * @param baseName The base name, used in the exception message.
     * @param requested The requested locale.
     * @param fallback The fallback locale, or {@link Locale#ROOT} for the base bundle.
     * @param loader Loads the bundle for a locale with ResourceBundle.getBundle, which may fall back to another
     *        locale, such as the JVM's default locale.
     * @return The bundle.
     * @throws MissingResourceException if there is no bundle for the requested locale, the fallback locale or the
     *         base bundle.
     */
    static ResourceBundle load(String baseName, Locale requested, Locale fallback,
            Function<Locale, ResourceBundle> loader)
    {
        ResourceBundle bundle = loader.apply(requested);
        if (isFoundFor(bundle, requested)) return bundle;
        if (!Locale.ROOT.equals(fallback))
        {
            if (isFoundFor(bundle, fallback)) return bundle;
            ResourceBundle fallbackBundle = loader.apply(fallback);
            if (isFoundFor(fallbackBundle, fallback)) return fallbackBundle;
        }
        if (Locale.ROOT.equals(bundle.getLocale())) return bundle;
        ResourceBundle baseBundle = loader.apply(Locale.ROOT);
        if (Locale.ROOT.equals(baseBundle.getLocale())) return baseBundle;
        throw new MissingResourceException("No bundle for " + baseName + " in locale " + requested
                + ", fallback locale " + fallback + " or the root locale", baseName, "");
    }

    /**
     * Determine whether a bundle was found for the given locale: that is, its locale is the given locale or one of
     * its parent locales, other than the root locale of a base bundle unless the given locale is the root locale.
     *
     * @param bundle The bundle.
     * @param locale The locale.
     * @return true if the bundle was found for the locale.
     */
    private static boolean isFoundFor(ResourceBundle bundle, Locale locale)
    {
        Locale found = bundle.getLocale();
        if (Locale.ROOT.equals(found)) return Locale.ROOT.equals(locale);
        return CANDIDATES.getCandidateLocales("", locale).contains(found);
    }
}
