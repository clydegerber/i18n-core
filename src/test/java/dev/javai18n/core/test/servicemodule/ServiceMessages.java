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
package dev.javai18n.core.test.servicemodule;

import java.util.Locale;
import dev.javai18n.core.NamespaceBundleLoader;

/**
 * Keeps a NamespaceBundleLoader in a static field, as NamespaceBundleLoader's documentation recommends. The test
 * copies this class into TestProvidersInModuleLayer's module, so that the bundles are loaded through that module's
 * provider, and shows that the module's class loader can be collected.
 */
public final class ServiceMessages
{
    /**
     * The loader, kept no longer than the class loader that loads this class.
     */
    private static final NamespaceBundleLoader MESSAGES =
            new NamespaceBundleLoader("dev.javai18n.core.test.servicetext.messages");

    private ServiceMessages()
    {
    }

    /**
     * Return the greeting in a locale, from the bundles that this class's class loader can see.
     *
     * @param locale The locale.
     * @return The greeting.
     */
    public static String greeting(Locale locale)
    {
        return MESSAGES.getBundle(locale, ServiceMessages.class.getClassLoader()).getString("greeting");
    }
}
