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

import java.util.ResourceBundle;
import java.util.Locale;
import dev.javai18n.core.AssociativeResourceBundleProvider;

/**
 * The provider that TestModuleServiceProvider's module declares as a service. The test copies this class into that
 * module, which is defined at run time in a new module layer; this module doesn't declare it. Its time to live comes
 * from the system property {@code dev.javai18n.core.test.ttl}, so that a test can set it for the copy.
 */
public class ServiceBundles extends AssociativeResourceBundleProvider
{
    /**
     * The system property that gives the time to live, in milliseconds.
     */
    public static final String TTL_PROPERTY = "dev.javai18n.core.test.ttl";

    /**
     * Construct the provider with the default suffix.
     */
    public ServiceBundles()
    {
    }

    /**
     * Return the time to live from the system property, or no expiration if it isn't set.
     *
     * @param baseName The base name.
     * @param locale The locale.
     * @return The time to live.
     */
    @Override
    public long getTimeToLive(String baseName, Locale locale)
    {
        return Long.getLong(TTL_PROPERTY, ResourceBundle.Control.TTL_NO_EXPIRATION_CONTROL);
    }
}
