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
import java.util.ResourceBundle;
import java.util.spi.AbstractResourceBundleProvider;
import java.lang.StackWalker.Option;

/**
 * A ResourceBundleProvider that uses an AssociativeResourceBundleLocator to load ResourceBundles
 * associated with a baseName. The association is done by adding a suffix ("Bundle" is the default) to the
 * baseName and searching for a java class, JSON file, XML file or properties file that matches the
 * constructed name.
 *
 * <p>A subclass, such as the one a module declares with {@code provides}, reads bundles from its own module,
 * following the convention of {@link AbstractResourceBundleProvider}. The bundles are therefore found whichever
 * module calls {@link ResourceBundle#getBundle(String, Locale)}, for example a framework such as Spring, provided
 * that the module opens the packages that contain them. An instance of this class itself, rather than a subclass,
 * reads bundles from the module of the code that calls {@link #getBundle}.</p>
 */
public class AssociativeResourceBundleProvider extends AbstractResourceBundleProvider
{
    private static final StackWalker STACK_WALKER =
            StackWalker.getInstance(Option.RETAIN_CLASS_REFERENCE);

    private final AssociativeResourceBundleLocator locator;

    /**
     * Return a ResourceBundle found by appending this provider's suffix to the baseName, or null. A subclass looks
     * in its own module; an instance of this class itself looks in the module of the code that calls this method.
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
        return locator.getBundle(baseName, locale, new ResourceStreamLoader(module));
    }

    /**
     * Return the module of the code that called {@link #getBundle}: the first class on the stack that is not in a
     * JDK module or in this library's module, other than {@link ModuleResourceBundleCallback}.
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
                        !(moduleName.equals("dev.javai18n.core") &&
                          !c.equals(ModuleResourceBundleCallback.class));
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
        locator = new AssociativeResourceBundleLocator(suffix);
    }
}
