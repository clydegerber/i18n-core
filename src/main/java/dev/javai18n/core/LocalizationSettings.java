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
import java.util.function.Supplier;

/**
 * JVM-wide settings for the locales that {@link LocalizationDelegate} uses: the locale a new {@link Localizable}
 * starts with, and the locale its bundles fall back to when none exists for the requested locale. Both default to
 * {@link Locale#getDefault()}, which suits a desktop application, where the JVM's default locale is the user's.
 *
 * <p>A server application usually serves users in many locales, and the JVM's default locale is the server's,
 * not the user's. Such an application can supply each new object's locale from the context of the current request,
 * and fall back to the base bundles or a locale of its own choosing rather than the server's:</p>
 * <pre>{@code
 * LocalizationSettings.setInitialLocaleSource(() -> currentRequestLocale());
 * LocalizationSettings.setFallbackLocaleSource(() -> Locale.ROOT);
 * }</pre>
 *
 * <p>Each setting is a {@link Supplier}, so it is evaluated when it is needed: the initial locale when an object
 * is constructed, and the fallback locale when its bundles are loaded, which happens on first use and when its
 * locale changes. Changing a setting does not affect bundles already loaded, in the same way that changing the
 * JVM's default locale does not.</p>
 *
 * <p>The settings apply to every {@code Localizable} in the JVM that uses this library's class, except
 * {@link LocalizableLogger}, which always starts with the JVM's default locale so that the language of the log
 * does not depend on the request that happened to create a logger. They are safe to change from any thread.</p>
 */
public final class LocalizationSettings
{
    /**
     * The source of the locale a new Localizable starts with.
     */
    private static volatile Supplier<Locale> initialLocaleSource = Locale::getDefault;

    /**
     * The source of the locale that bundles fall back to.
     */
    private static volatile Supplier<Locale> fallbackLocaleSource = Locale::getDefault;

    private LocalizationSettings()
    {
    }

    /**
     * Set the source of the locale that a new {@link Localizable} starts with. The source is called once for each
     * object, when it is constructed. If it returns null, the object starts with {@link Locale#getDefault()}.
     *
     * @param source The source of the initial locale.
     * @throws NullPointerException if source is null.
     */
    public static void setInitialLocaleSource(Supplier<Locale> source)
    {
        if (null == source) throw new NullPointerException("source is null");
        initialLocaleSource = source;
    }

    /**
     * Return the source of the locale that a new {@link Localizable} starts with.
     *
     * @return The source of the initial locale; {@code Locale::getDefault} unless it has been changed.
     */
    public static Supplier<Locale> getInitialLocaleSource()
    {
        return initialLocaleSource;
    }

    /**
     * Return the locale that a new {@link Localizable} starts with, from the initial locale source.
     *
     * @return The locale from the initial locale source, or {@link Locale#getDefault()} if the source returns null.
     */
    public static Locale getInitialLocale()
    {
        Locale locale = initialLocaleSource.get();
        return (null == locale) ? Locale.getDefault() : locale;
    }

    /**
     * Set the source of the locale that bundles fall back to when none exists for the requested locale or its
     * parent locales. {@link Locale#ROOT}, or a source that returns null, means no fallback locale: the lookup
     * goes straight to the base bundle. The source is called each time an object's bundles are loaded.
     *
     * @param source The source of the fallback locale.
     * @throws NullPointerException if source is null.
     */
    public static void setFallbackLocaleSource(Supplier<Locale> source)
    {
        if (null == source) throw new NullPointerException("source is null");
        fallbackLocaleSource = source;
    }

    /**
     * Return the source of the locale that bundles fall back to.
     *
     * @return The source of the fallback locale; {@code Locale::getDefault} unless it has been changed.
     */
    public static Supplier<Locale> getFallbackLocaleSource()
    {
        return fallbackLocaleSource;
    }

    /**
     * Return the locale that bundles fall back to, from the fallback locale source.
     *
     * @return The locale from the fallback locale source, or {@link Locale#ROOT}, meaning the base bundle, if the
     *         source returns null.
     */
    public static Locale getFallbackLocale()
    {
        Locale locale = fallbackLocaleSource.get();
        return (null == locale) ? Locale.ROOT : locale;
    }

    /**
     * Restore both settings to their defaults, {@code Locale::getDefault}.
     */
    public static void restoreDefaults()
    {
        initialLocaleSource = Locale::getDefault;
        fallbackLocaleSource = Locale::getDefault;
    }
}
