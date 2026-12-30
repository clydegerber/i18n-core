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
import java.util.Locale;
import java.util.ResourceBundle;

/**
 * A provider that loads bundles from a class loader with a control, for code in an unnamed module, on the class path,
 * while this library is in a named module, on the module path. A named module can't pass a control to
 * ResourceBundle.getBundle, but it can call the control's methods itself, so these bundles are found, read and
 * cached as on the class path.
 */
final class ControlProvider extends AssociativeResourceBundleProvider
{
    private final AssociativeResourceBundleControl control;

    private final ClassLoader loader;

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
     * Return the bundle for exactly the given locale, in the first of the control's formats that has one, or null.
     *
     * @param baseName The base name.
     * @param locale The locale.
     * @return The bundle, or null.
     */
    @Override
    public ResourceBundle getBundle(String baseName, Locale locale)
    {
        for (String format : control.getFormats(baseName))
        {
            try
            {
                ResourceBundle bundle = control.newBundle(baseName, locale, format, loader, false);
                if (null != bundle) return bundle;
            }
            catch (IllegalAccessException | InstantiationException | IOException | ClassCastException e)
            {
                // As ResourceBundle.getBundle does, try the next format.
            }
        }
        return null;
    }

    /**
     * Return the control's time to live.
     *
     * @param baseName The base name.
     * @param locale The locale.
     * @return The time to live.
     */
    @Override
    public long getTimeToLive(String baseName, Locale locale)
    {
        return control.getTimeToLive(baseName, locale);
    }

    /**
     * Describe where the bundles are read from, for error messages.
     *
     * @return A description.
     */
    @Override
    public String toString()
    {
        return "class loader " + loader;
    }
}
