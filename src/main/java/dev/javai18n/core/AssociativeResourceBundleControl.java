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
import java.net.JarURLConnection;
import java.net.URL;
import java.net.URLConnection;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.ResourceBundle;
import java.util.ResourceBundle.Control;
import java.util.jar.JarEntry;

/**
 * A ResourceBundle.Control that uses AssociativeResourceBundleLocators to load ResourceBundles
 * associated with a baseName. The association is done by adding a suffix ("Bundle" is the default) to the
 * baseName and searching for a java class, JSON file, XML file or properties file that matches the
 * constructed name. If no ResourceBundle is found for the constructed name, it tries the default suffix
 * "Bundle" (when a different suffix was given) and then the baseName alone. The ResourceBundle class asks
 * for each format in turn, so within each format the names are tried in that order.
 * <p>
 * Falling back to "Bundle" keeps bundles that use the default suffix, such as those of other libraries
 * built on this one, loadable on the class path, where a single control serves every class.
 * <p>
 * The control can be passed to ResourceBundle.getBundle only from the class path: the JDK throws
 * UnsupportedOperationException when a named module passes one. The JDK caches bundles by base name, locale and
 * class loader, but not by control, so a call that passes this control can be given a bundle that a plain call in
 * the same class loader loaded, and the reverse. {@link NamespaceBundleLoader} avoids both problems.
 */
public class AssociativeResourceBundleControl extends Control
{
    private static final String DEFAULT_SUFFIX = "Bundle";

    private final List<AssociativeResourceBundleLocator> locators;

    /**
     * The suffix each locator in {@link #locators} appends, in the same order.
     */
    private final List<String> suffixes;

    /**
     * Construct an AssociativeResourceBundleControl with an AssociativeResourceBundleLocator that
     * uses the suffix "Bundle" to locate ResourceBundles.
     */
    public AssociativeResourceBundleControl()
    {
        this(DEFAULT_SUFFIX);
    }

    /**
     * Construct an AssociativeResourceBundleControl that locates ResourceBundles using the given suffix
     * first, then the default suffix "Bundle", then no suffix.
     *
     * @param suffix
     *        The string appended to a baseName to form the name of its associated ResourceBundle.
     * @throws NullPointerException
     *         If suffix is null.
     */
    public AssociativeResourceBundleControl(String suffix)
    {
        if (null == suffix) throw new NullPointerException("suffix is null");
        List<String> names = new ArrayList<>();
        names.add(suffix);
        if (!DEFAULT_SUFFIX.equals(suffix)) names.add(DEFAULT_SUFFIX);
        if (!suffix.isEmpty()) names.add("");
        suffixes = List.copyOf(names);
        List<AssociativeResourceBundleLocator> list = new ArrayList<>();
        for (String name : suffixes)
        {
            list.add(new AssociativeResourceBundleLocator(name));
        }
        locators = List.copyOf(list);
    }

    /**
     * Returns the list of formats from the locator.
     * @param baseName Ignored
     * @return The list of formats from the locator.
     */
    @Override
    public List<String> getFormats(String baseName)
    {
        return locators.get(0).getFormats();
    }

    /**
     * Locate a ResourceBundle for the given baseName plus this control's suffix for the given locale, format and
     * loader, falling back to the default suffix and then to the baseName alone.
     *
     * @param baseName
     *        the base bundle name of the resource bundle, to which the suffix will be appended to locate the
     *        ResourceBundle
     * @param locale
     *        the locale for which the resource bundle should be instantiated
     * @param format
     *        the resource bundle format to be loaded (must be one of the strings in the formats object)
     * @param loader
     *        the {@code ClassLoader} to use to load the bundle and delegate bundles.
     * @param reload
     *        the flag to indicate bundle and delegate bundle reloading; {@code true}
     *        if reloading an expired resource bundle,
     *        {@code false} otherwise
     * @return The ResourceBundle instance, or null if none could be found.
     * @throws IllegalArgumentException
     *        if {@code format} is unknown, or if the resource
     *        found for the given parameters contains malformed data.
     * @throws IllegalAccessException
     *        if the class or its nullary constructor is not
     *        accessible.
     * @throws InstantiationException
     *        if the initialization provoked by this method fails.
     * @throws IOException
     *        if an error occurred when reading resources using
     *        any I/O operations
     */
    @Override
    public ResourceBundle newBundle(String baseName,
                                    Locale locale,
                                    String format,
                                    ClassLoader loader,
                                    boolean reload)
                            throws IllegalAccessException,
                                   InstantiationException,
                                   IOException
    {
        ResourceStreamLoader streamLoader = new ResourceStreamLoader(loader);
        for (AssociativeResourceBundleLocator locator : locators)
        {
            ResourceBundle rb = locator.newBundle(baseName, locale, format, streamLoader, reload);
            if (null != rb) return rb;
        }
        return null;
    }

    /**
     * Determine whether a cached bundle needs to be reloaded because its file has changed since it was loaded.
     * The JDK calls this only when a cached bundle has expired, which happens only if {@link #getTimeToLive} is
     * overridden to return a time to live; by default bundles are cached without expiring.
     *
     * <p>{@link Control#needsReload} looks for the file under the base name without a suffix, so it would never see
     * a change to a file such as {@code InvoiceBundle.json}. This method builds the names the same way this
     * control's locators do, tries them in the same order, and compares the last-modified time of the first file
     * that exists with the time the bundle was loaded. Like the JDK's implementation, it reports false if no file
     * is found or its time cannot be read.</p>
     *
     * <p>Reloading applies only on the class path. In a named module, {@link java.util.ResourceBundle#getBundle}
     * does not accept a control, and bundles found through a
     * {@link java.util.spi.ResourceBundleProvider} are cached without expiring.</p>
     *
     * @param baseName The base bundle name of the resource bundle, without a suffix.
     * @param locale The locale for which the bundle was loaded.
     * @param format The format of the cached bundle, one of the strings {@link #getFormats} returns.
     * @param loader The class loader the bundle was loaded with.
     * @param bundle The cached bundle.
     * @param loadTime The time the bundle was loaded and put in the cache, in milliseconds since the epoch.
     * @return true if the file is at least as new as the bundle; false otherwise.
     * @throws NullPointerException if baseName, locale, format, loader or bundle is null.
     */
    @Override
    public boolean needsReload(String baseName, Locale locale, String format, ClassLoader loader,
                               ResourceBundle bundle, long loadTime)
    {
        if (null == baseName) throw new NullPointerException("baseName is null");
        if (null == locale) throw new NullPointerException("locale is null");
        if (null == format) throw new NullPointerException("format is null");
        if (null == loader) throw new NullPointerException("loader is null");
        if (null == bundle) throw new NullPointerException("bundle is null");
        String extension = format.startsWith("java.") ? format.substring(5) : format;
        for (String suffix : suffixes)
        {
            URL url = loader.getResource(toResourceName(toBundleName(baseName + suffix, locale), extension));
            if (null != url) return lastModified(url) >= loadTime;
        }
        return false;
    }

    /**
     * Return the last-modified time of a resource, as {@link Control#needsReload} reads it.
     *
     * @param url The resource.
     * @return Its last-modified time in milliseconds since the epoch, or 0 if it cannot be read.
     */
    private static long lastModified(URL url)
    {
        try
        {
            URLConnection connection = url.openConnection();
            connection.setUseCaches(false);
            if (connection instanceof JarURLConnection)
            {
                JarEntry entry = ((JarURLConnection) connection).getJarEntry();
                return (null == entry) ? 0 : Math.max(entry.getTime(), 0);
            }
            return connection.getLastModified();
        }
        catch (IOException e)
        {
            return 0;
        }
    }
}
