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
package dev.javai18n.core.test.othermodule;

import java.util.Locale;
import java.util.ResourceBundle;

/**
 * Calls ResourceBundle.getBundle from the module this class is defined in. TestProviderFromOtherModule copies this
 * class into a separate module, so that getBundle is called from a module other than the one that provides the
 * bundles, as it is when a framework such as Spring calls it. This package is not exported, so the copy's module
 * can contain the same package.
 */
public final class OtherModuleCaller
{
    private OtherModuleCaller()
    {
    }

    /**
     * Call ResourceBundle.getBundle from this class's module.
     *
     * @param baseName The base name.
     * @param locale The locale.
     * @return The bundle.
     */
    public static ResourceBundle getBundle(String baseName, Locale locale)
    {
        return ResourceBundle.getBundle(baseName, locale);
    }
}
