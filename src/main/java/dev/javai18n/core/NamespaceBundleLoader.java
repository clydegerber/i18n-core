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
 * Loads the bundles that share a base name, such as {@code com.example.messages}, the way a {@link Localizable}
 * loads its own: in any of this library's formats, from any class loader, and falling back as
 * {@link LocalizationSettings} says rather than to the JVM's default locale.
 *
 * <p>A plain {@code ResourceBundle.getBundle(baseName, locale)} call finds JSON and XML bundles only when the JDK
 * applies this library's control, which it does only on the class path, and only when the library is on the
 * application class path. This class works in a Spring Boot executable jar, a web application or an application
 * server too, and on the module path.</p>
 *
 * <p>For the base name {@code com.example.messages}, a bundle is looked up as
 * {@code com/example/messagesBundle}, then as {@code com/example/messages}, as a Java class, a JSON file, an XML
 * file and a properties file, so a translation can be in a different format from its base bundle.</p>
 *
 * <p>On the class path, bundles are loaded from the given class loader with this library's
 * {@link AssociativeResourceBundleControl}, in a cache of their own for each instance, so that a plain getBundle call for the same
 * base name in the same class loader neither affects them nor sees them.</p>
 *
 * <p>On the module path, bundles are loaded through the provider interface that the JDK derives from the base
 * name, such as {@code com.example.spi.messagesProvider}. The module that contains the bundles provides that
 * interface with a subclass of {@link AssociativeResourceBundleProvider} and exports the interface's package, at
 * least to {@code dev.javai18n.core}. It needs no {@code uses} declaration and no
 * {@link GetResourceBundleCallback}. The base name must therefore have a package.</p>
 *
 * <p>An adapter that has settings of its own, such as a framework's message source, can give an instance its own
 * control and fallback locale with {@link #NamespaceBundleLoader(String, AssociativeResourceBundleControl, Supplier)}.
 * </p>
 *
 * <p>An instance is thread-safe. It holds the class loader it last loaded from, so keep it no longer than that
 * class loader, for example in a static field of a class that the same class loader loads.</p>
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
     * The class loader that {@link #isolatedLoader} or the module path's provider interface was prepared for.
     */
    private ClassLoader preparedFor;

    /**
     * On the class path, the class loader that delegates to {@link #preparedFor}, which bundles are loaded through.
     */
    private ClassLoader isolatedLoader;

    /**
     * On the module path, the provider that the module containing the base name's package declares as a service,
     * among those {@link #preparedFor} can see, or null if there is none.
     */
    private AssociativeResourceBundleProvider moduleProvider;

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
     * passed from a named module, so the control is not used, and the provider of the module that contains the
     * bundles decides how they are read.</p>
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
            AssociativeResourceBundleProvider provider = prepareModule(loader);
            if (null != provider)
            {
                return BundleFallback.load(baseName, locale, fallback,
                        l -> ModuleBundleLookup.getBundle(provider, baseName, l));
            }
            return BundleFallback.load(baseName, locale, fallback, l -> ResourceBundle.getBundle(baseName, l));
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
     * On the module path, find the provider that the module containing the base name's package declares as a
     * service. If there is none, let this library's module use the provider interface for the base name, if the
     * given class loader can load it, so that ResourceBundle.getBundle, called from this module, finds its providers.
     *
     * @param loader The class loader.
     * @return The provider the module declares as a service, or null.
     */
    private synchronized AssociativeResourceBundleProvider prepareModule(ClassLoader loader)
    {
        if (loader == preparedFor) return moduleProvider;
        moduleProvider = null;
        int lastDot = baseName.lastIndexOf('.');
        if (0 < lastDot)
        {
            moduleProvider = ModuleBundleLookup.providerFor(baseName.substring(0, lastDot), loader);
        }
        if (0 < lastDot && null == moduleProvider)
        {
            String providerName = baseName.substring(0, lastDot) + ".spi." + baseName.substring(lastDot + 1)
                    + "Provider";
            try
            {
                NamespaceBundleLoader.class.getModule().addUses(Class.forName(providerName, false, loader));
            }
            catch (ClassNotFoundException ex)
            {
                // No provider interface: getBundle finds only what it would find without one.
            }
        }
        preparedFor = loader;
        return moduleProvider;
    }
}
