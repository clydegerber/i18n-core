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

/**
 * A class loader that delegates every request to its parent. The JDK caches bundles by base name, locale and class
 * loader, but not by Control, so loading bundles through one of these gives a {@link NamespaceBundleLoader} its own
 * entries in that cache, apart from those of plain ResourceBundle.getBundle calls in the same class loader.
 */
final class DelegatingClassLoader extends ClassLoader
{
    static
    {
        registerAsParallelCapable();
    }

    /**
     * Construct a DelegatingClassLoader.
     *
     * @param parent The class loader that every request is delegated to.
     */
    DelegatingClassLoader(ClassLoader parent)
    {
        super(parent);
    }
}
