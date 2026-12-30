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
 * PROTOTYPE: lets this library call {@code ResourceBundle.getBundle(baseName, locale, module)} on behalf of another
 * module. The JDK then uses that module's providers for the base name only if this library's module can access the
 * provider interface the JDK derives from the base name, {@code <package>.spi.<SimpleName>Provider}, and declares
 * {@code uses} for it. The module that defines the interface exports its package, at least to
 * {@code dev.javai18n.core}; this class adds the {@code uses} declaration at run time.
 */
final class JdkProviders
{
    private JdkProviders()
    {
    }

    /**
     * Let this library's module use the provider interface for a base name, if the given module's class loader can
     * load it.
     *
     * @param baseName The base name.
     * @param loader The class loader that can load the provider interface.
     * @return The module that defines the provider interface, or null if there is none.
     */
    static Module prepare(String baseName, ClassLoader loader)
    {
        int lastDot = baseName.lastIndexOf('.');
        if (0 >= lastDot || null == loader) return null;
        String providerName = baseName.substring(0, lastDot) + ".spi." + baseName.substring(lastDot + 1) + "Provider";
        try
        {
            Class<?> service = Class.forName(providerName, false, loader);
            JdkProviders.class.getModule().addUses(service);
            return service.getModule().isNamed() ? service.getModule() : null;
        }
        catch (ClassNotFoundException ex)
        {
            return null;
        }
    }
}
