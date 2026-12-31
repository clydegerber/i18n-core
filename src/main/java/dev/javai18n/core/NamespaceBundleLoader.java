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
import java.util.function.Supplier;

/**
 * Looks up bundles by base name, such as {@code com.example.messages}, rather than by class as a {@link Localizable}
 * object does. It is the base for extending this library to server frameworks. A framework looks text up through
 * an API of its own, such as a message source, an i18n provider or a validation message interpolator, by a base
 * name and a key, and an adapter that implements that API can load the bundles with this class. Nothing else in
 * this library uses it: {@link Localizable} objects load their bundles without it, and they don't depend on any of
 * its state or behaviour.
 *
 * <p>It is designed to:</p>
 * <ul>
 * <li>find bundles in any of this library's formats, a Java class, a JSON file, an XML file or a properties file,
 * so that a translation can be in a different format from its base bundle;</li>
 * <li>work in every deployment. On the class path, a plain call to {@code ResourceBundle.getBundle(baseName,
 * locale)}, one that doesn't go through this library, finds JSON and XML bundles only when the library is on the
 * application class path; this class finds them in a Spring Boot executable jar, a web application or an
 * application server too, and on the module path;</li>
 * <li>fall back as {@link LocalizationSettings} says, as a {@link Localizable} object does, rather than to the
 * JVM's default locale;</li>
 * <li>keep its bundles apart from those of plain calls for the same base name, so that neither affects the
 * other.</li>
 * </ul>
 *
 * <p>For the base name {@code com.example.messages}, a bundle is looked up as
 * {@code com/example/messagesBundle}, then as {@code com/example/messages}, as a Java class, a JSON file, an XML
 * file and a properties file, so a translation can be in a different format from its base bundle.</p>
 *
 * <p>On the class path, bundles are loaded from the given class loader with this library's
 * {@link AssociativeResourceBundleControl}, in a cache of their own for each instance, so that a plain call for the
 * same base name in the same class loader neither affects them nor sees them.</p>
 *
 * <p>On the module path, bundles are loaded by {@link ResourceBundle#getBundle(String, Locale, Module)} on behalf of
 * the module that defines the provider interface the JDK derives from the base name, such as
 * {@code com.example.spi.messagesProvider} for {@code com.example.messages}. That module declares {@code uses} for
 * the interface and exports its package to {@code dev.javai18n.core}, as {@link AssociativeResourceBundleProvider}
 * describes, and the same declarations serve a plain call from that module. The JDK caches the bundles. If the given
 * class loader can't load the interface, or a class in an unnamed module defines it, the bundles are loaded from the
 * class loader with the control, as on the class path.</p>
 *
 * <p>An adapter that has settings of its own, such as a framework's message source, can give an instance its own
 * control and fallback locale with {@link #NamespaceBundleLoader(String, AssociativeResourceBundleControl, Supplier)}.
 * </p>
 *
 * <p>An instance is thread-safe. It holds the class loader it last loaded from, so keep it no longer than that
 * class loader. Keep it in a static field of a class that the same class loader loads, or in an object that the
 * application creates, such as a framework's bean. Don't keep it in a static field of a class that a shared or
 * parent class loader loads: when an application server undeploys a web application, or a framework reloads an
 * application in development, the instance would keep the old class loader and all of its classes from being
 * collected.</p>
 *
 * <pre>{@code
 * public final class Messages
 * {
 *     // Loaded by the application's class loader, so this field lasts no longer than that class loader.
 *     private static final NamespaceBundleLoader MESSAGES = new NamespaceBundleLoader("com.example.messages");
 *
 *     private Messages()
 *     {
 *     }
 *
 *     public static String get(String key, Locale locale)
 *     {
 *         return MESSAGES.getBundle(locale, Messages.class.getClassLoader()).getString(key);
 *     }
 * }
 * }</pre>
 *
 * <p>Passing the class's own class loader, rather than relying on the thread's context class loader, ties the
 * instance to that one class loader.</p>
 */
public class NamespaceBundleLoader
{
    /**
     * The base name of the bundles.
     */
    private final String baseName;

    /**
     * The control that bundles are loaded with on the class path.
     */
    private final AssociativeResourceBundleControl control;

    /**
     * Supplies the locale that bundles fall back to.
     */
    private final Supplier<Locale> fallbackLocaleSource;

    /**
     * The class loader that {@link #isolatedLoader}, {@link #bundleModule} or {@link #controlProvider} was prepared
     * for.
     */
    private ClassLoader preparedFor;

    /**
     * On the class path, the class loader that delegates to {@link #preparedFor}, which bundles are loaded through.
     */
    private ClassLoader isolatedLoader;

    /**
     * On the module path, the named module that defines the base name's provider interface, or null.
     */
    private Module bundleModule;

    /**
     * On the module path, when no named module defines the base name's provider interface, what loads the bundles
     * from {@link #preparedFor} with the control.
     */
    private ControlProvider controlProvider;

    /**
     * Construct a loader for the bundles that share a base name, with this library's default control, falling back
     * as {@link LocalizationSettings} says.
     *
     * @param baseName The base name, such as {@code com.example.messages}.
     * @throws NullPointerException if baseName is null.
     */
    public NamespaceBundleLoader(String baseName)
    {
        this(baseName, null, null);
    }

    /**
     * Construct a loader for the bundles that share a base name, with its own control and fallback locale.
     *
     * <p>On the class path, the control loads the bundles, so a subclass of {@link AssociativeResourceBundleControl}
     * can give them another suffix or a time to live, after which a changed bundle is read again. Its fallback
     * locale is not used: whatever it falls back to, a bundle is used only if it was found for the requested locale,
     * failing that for the fallback locale, and failing that the base bundle. On the module path, no control can be
     * passed from a named module, so the control is used only when the bundles are loaded from the class loader, and
     * otherwise the module's provider decides how they are read.</p>
     *
     * @param baseName The base name, such as {@code com.example.messages}.
     * @param control The control to load bundles with on the class path, or null for this library's default
     *        control.
     * @param fallbackLocaleSource Supplies the locale that bundles fall back to, at each lookup, or null to use
     *        {@link LocalizationSettings#getFallbackLocale()}. A source that returns null or {@link Locale#ROOT}
     *        falls back to the base bundle.
     * @throws NullPointerException if baseName is null.
     */
    public NamespaceBundleLoader(String baseName, AssociativeResourceBundleControl control,
            Supplier<Locale> fallbackLocaleSource)
    {
        if (null == baseName) throw new NullPointerException("baseName is null");
        this.baseName = baseName;
        this.control = (null != control) ? control : AssociativeResourceBundleControlProvider.CONTROL;
        this.fallbackLocaleSource = (null != fallbackLocaleSource) ? fallbackLocaleSource
                : LocalizationSettings::getFallbackLocale;
    }

    /**
     * Return the base name of the bundles.
     *
     * @return The base name.
     */
    public String getBaseName()
    {
        return baseName;
    }

    /**
     * Return the bundle for a locale, from the current thread's context class loader, or this library's class loader
     * if the thread has none.
     *
     * @param locale The locale.
     * @return The bundle for the locale, or for the fallback locale or the base bundle if there is none for it.
     * @throws NullPointerException if locale is null.
     * @throws MissingResourceException if there is no bundle for the locale, the fallback locale or the base name.
     */
    public ResourceBundle getBundle(Locale locale)
    {
        ClassLoader contextLoader = Thread.currentThread().getContextClassLoader();
        return getBundle(locale, (null != contextLoader) ? contextLoader : NamespaceBundleLoader.class.getClassLoader());
    }

    /**
     * Return the bundle for a locale, from the given class loader.
     *
     * @param locale The locale.
     * @param loader The class loader that the bundles, or on the module path their provider interface, are visible
     *        to.
     * @return The bundle for the locale, or for the fallback locale or the base bundle if there is none for it.
     * @throws NullPointerException if locale or loader is null.
     * @throws MissingResourceException if there is no bundle for the locale, the fallback locale or the base name.
     */
    public ResourceBundle getBundle(Locale locale, ClassLoader loader)
    {
        if (null == locale) throw new NullPointerException("locale is null");
        if (null == loader) throw new NullPointerException("loader is null");
        Locale fallback = fallbackLocaleSource.get();
        if (null == fallback) fallback = Locale.ROOT;
        if (LibraryMode.MODULE_PATH)
        {
            Object source = prepareModule(loader);
            if (source instanceof Module module)
            {
                return BundleFallback.load(baseName, locale, fallback,
                        l -> ResourceBundle.getBundle(baseName, l, module));
            }
            ControlProvider provider = (ControlProvider) source;
            return BundleFallback.load(baseName, locale, fallback, l -> provider.getBundle(baseName, l));
        }
        ClassLoader isolated = isolate(loader);
        return BundleFallback.load(baseName, locale, fallback,
                l -> ResourceBundle.getBundle(baseName, l, isolated, control));
    }

    /**
     * On the class path, return the class loader that delegates to the given one, creating it if the given class
     * loader is not the one last used.
     *
     * @param loader The class loader.
     * @return The class loader that bundles are loaded through.
     */
    private synchronized ClassLoader isolate(ClassLoader loader)
    {
        if (loader != preparedFor)
        {
            isolatedLoader = new DelegatingClassLoader(loader);
            preparedFor = loader;
        }
        return isolatedLoader;
    }

    /**
     * On the module path, find the named module that defines the base name's provider interface, if the given class
     * loader can load it, and prepare this library to load bundles on its behalf. Otherwise, as when the bundles are
     * on the class path, return what loads them from the class loader with this loader's control.
     *
     * @param loader The class loader.
     * @return The module, or a ControlProvider.
     */
    private synchronized Object prepareModule(ClassLoader loader)
    {
        if (loader != preparedFor)
        {
            bundleModule = JdkProviders.prepare(baseName, loader);
            controlProvider = (null == bundleModule) ? new ControlProvider(control, loader) : null;
            preparedFor = loader;
        }
        return (null != bundleModule) ? bundleModule : controlProvider;
    }
}
