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
package dev.javai18n.core.test.servicepack;

import dev.javai18n.core.AssociativeResourceBundleProvider;
import dev.javai18n.core.test.servicemodule.spi.ServiceGreeterProvider;

/**
 * The provider of a language pack for ServiceGreeter, which reads the pack's translations from this package. The
 * test copies this class into the pack's module, which is defined at run time in a new module layer.
 */
public class PackBundles extends AssociativeResourceBundleProvider implements ServiceGreeterProvider
{
    /**
     * Construct the provider, reading from this package.
     */
    public PackBundles()
    {
        super("Bundle", PackBundles.class.getPackageName());
    }
}
