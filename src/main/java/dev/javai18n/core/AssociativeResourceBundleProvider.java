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

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.ResourceBundle;
import java.util.spi.AbstractResourceBundleProvider;
import java.lang.StackWalker.Option;
import static dev.javai18n.core.LocalizableLogger.I18N_LOGGER;

/**
 * A ResourceBundleProvider that uses AssociativeResourceBundleLocators to load ResourceBundles
 * associated with a baseName. The association is done by adding a suffix ("Bundle" is the default) to the
 * baseName and searching for a java class, JSON file, XML file or properties file that matches the
 * constructed name. As {@link AssociativeResourceBundleControl} does on the class path, it tries the formats in
 * that order, and within each format it tries the name with the suffix, then with the default suffix "Bundle"
 * (when a different suffix was given), and then the baseName alone. The module path therefore finds the same
 * bundles as the class path.
 *
 * <p>A subclass reads bundles from its own module, following the convention of
 * {@link AbstractResourceBundleProvider}, so the module must open the packages that contain them to
 * {@code dev.javai18n.core}. An instance of this class itself, rather than a subclass, reads bundles from the module
 * of the code that calls {@link #getBundle}.</p>
 *
 * <p>On the module path, the JDK finds the providers of a bundle through the
 * {@link java.util.spi.ResourceBundleProvider} interface it derives from the base name: for
 * {@code com.example.Invoice}, the interface {@code com.example.spi.InvoiceProvider}. The module that contains the
 * bundles defines an interface for each base name and implements them with a subclass:</p>
 * <pre>{@code
 * public interface InvoiceProvider extends ResourceBundleProvider {}
 *
 * public class Bundles extends AssociativeResourceBundleProvider implements InvoiceProvider {}
 * }</pre>
 * <p>and declares, in its {@code module-info.java}:</p>
 * <pre>{@code
 * exports com.example.spi to dev.javai18n.core;
 * opens com.example to dev.javai18n.core;
 * uses com.example.spi.InvoiceProvider;
 * provides com.example.spi.InvoiceProvider with com.example.internal.Bundles;
 * }</pre>
 * <p>These declarations serve lookups through this library, by a {@code Localizable} object or a
 * {@link NamespaceBundleLoader}, which call {@link ResourceBundle#getBundle(String, Locale, Module)} on the module's
 * behalf, and plain calls, ones to {@code ResourceBundle.getBundle} that don't go through this library, from the
 * module itself. A plain call from another module, such as a framework's, finds the bundles if that module declares
 * {@code uses} for the interface or is an automatic module. If the module exports the {@code spi} package to every
 * module, another module can provide translations too; see
 * {@link #AssociativeResourceBundleProvider(String, String)}.</p>
 *
 * <p>The JDK caches the bundles. {@link ResourceBundle#clearCache(ClassLoader)} with the module's class loader
 * removes them.</p>
 */
public class AssociativeResourceBundleProvider extends AbstractResourceBundleProvider
{
    private static final StackWalker STACK_WALKER =
            StackWalker.getInstance(Option.RETAIN_CLASS_REFERENCE);

    private static final String DEFAULT_SUFFIX = "Bundle";

    /**
     * The locators for this provider's suffix, the default suffix and no suffix, in the order they are tried.
     */
    private final List<AssociativeResourceBundleLocator> locators;

    /**
     * The package this provider reads bundles from in place of each base name's own package, or null to read them
     * from the base name's package.
     */
    private final String bundlePackage;


    /**
     * Return a ResourceBundle found by appending this provider's suffix, the default suffix or no suffix to the
     * baseName, or null. A subclass looks in its own module; an instance of this class itself looks in the module of
     * the code that calls this method.
     *
     * @param baseName
     *        The baseName of the desired resource bundle to which this provider's suffix will be appended prior to
     *        search.
     * @param locale
     *         The desired locale for the ResourceBundle
     * @return A ResourceBundle or null.
     * @throws NullPointerException
     *         If baseName or locale is null.
     */
    @Override
    public ResourceBundle getBundle(String baseName, Locale locale)
    {
        Module module = (AssociativeResourceBundleProvider.class == getClass())
                ? callerModule() : getClass().getModule();
        ResourceStreamLoader loader = new ResourceStreamLoader(module);
        String name = (null == bundlePackage) ? baseName
                : bundlePackage + "." + baseName.substring(baseName.lastIndexOf('.') + 1);
        for (String format : locators.get(0).getFormats())
        {
            for (AssociativeResourceBundleLocator locator : locators)
            {
                try
                {
                    ResourceBundle rb = locator.newBundle(name, locale, format, loader, false);
                    if (null != rb) return rb;
                }
                catch (ClassCastException e)
                {
                    // A class with the name that is not a ResourceBundle, such as the Localizable class itself when
                    // the name has no suffix. As ResourceBundle.getBundle does with a Control, try the next name.
                }
                catch (IllegalAccessException | InstantiationException | IOException e)
                {
                    I18N_LOGGER.log(
                            System.Logger.Level.WARNING, "resource.bundle.load.error",
                            e.getClass().getName(), baseName, (null == locale) ? "ROOT" : locale.getDisplayName(),
                            e);
                }
            }
        }
        return null;
    }

    /**
     * Return the module of the code that called {@link #getBundle}: the first class on the stack that is not in a
     * JDK module or in this library's module.
     *
     * @return The caller's module.
     * @throws IllegalStateException if no such class is on the stack.
     */
    private static Module callerModule()
    {
        return STACK_WALKER.walk(s ->
            s.map(StackWalker.StackFrame::getDeclaringClass)
             .filter(c ->
             {
                 String moduleName = c.getModule().getName();
                 if (null == moduleName) return true;
                 return !moduleName.startsWith("java.") &&
                        !moduleName.startsWith("jdk.") &&
                        !moduleName.equals("dev.javai18n.core");
             })
             .findFirst()
             .orElseThrow(() -> new IllegalStateException("Unable to identify caller module"))
             .getModule());
    }

    /**
     * Constructs an AssociativeResourceBundleProvider that uses an AssociativeResourceBundleLocator with
     * the suffix "Bundle" to locate ResourceBundles.
     */
    public AssociativeResourceBundleProvider()
    {
        this("Bundle");
    }

    /**
     * Constructs an AssociativeResourceBundleProvider that uses an AssociativeResourceBundleLocator with
     * the given suffix to locate ResourceBundles. A module's provider implementation selects a suffix by
     * calling this constructor from its own public no-argument constructor.
     *
     * @param suffix
     *        The string appended to a baseName to form the name of its associated ResourceBundle.
     * @throws NullPointerException
     *         If suffix is null.
     */
    public AssociativeResourceBundleProvider(String suffix)
    {
        this(suffix, null);
    }

    /**
     * Constructs an AssociativeResourceBundleProvider that uses the given suffix and reads bundles from the given
     * package of its own module, rather than from the package of each base name. A language pack, a module that adds
     * translations for bundles that belong to another module, calls this constructor from its provider's public
     * no-argument constructor.
     *
     * <p>A language pack can't keep its files at the paths of the other module's bundles, because a directory of
     * files is a package and two modules in one layer can't contain the same package. It keeps them in a package of
     * its own instead, which it opens to {@code dev.javai18n.core}. A bundle for the base name
     * {@code com.example.app.Invoice} is then read as {@code com/example/app/fr/InvoiceBundle_fr.json}, for example,
     * when the package is {@code com.example.app.fr}:</p>
     * <pre>{@code
     * public class FrenchBundles extends AssociativeResourceBundleProvider implements InvoiceProvider
     * {
     *     public FrenchBundles()
     *     {
     *         super("Bundle", "com.example.app.fr");
     *     }
     * }
     * }</pre>
     * <p>Only the simple name of the base name is kept, so base names from different packages that share a simple
     * name need providers that read from different packages. The package holds only the pack's translations, so the
     * base bundle and any other locale still come from the other module.</p>
     *
     * @param suffix
     *        The string appended to a baseName to form the name of its associated ResourceBundle.
     * @param bundlePackage
     *        The package, such as {@code com.example.app.fr}, that contains the bundles, or null to read each bundle
     *        from the package of its base name.
     * @throws NullPointerException
     *         If suffix is null.
     */
    public AssociativeResourceBundleProvider(String suffix, String bundlePackage)
    {
        this.bundlePackage = bundlePackage;
        List<AssociativeResourceBundleLocator> list = new ArrayList<>();
        list.add(new AssociativeResourceBundleLocator(suffix));
        if (!DEFAULT_SUFFIX.equals(suffix)) list.add(new AssociativeResourceBundleLocator(DEFAULT_SUFFIX));
        if (!suffix.isEmpty()) list.add(new AssociativeResourceBundleLocator(""));
        locators = List.copyOf(list);
    }
}
