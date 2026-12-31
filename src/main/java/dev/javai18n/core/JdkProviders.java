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

import static dev.javai18n.core.LocalizableLogger.I18N_LOGGER;

/**
 * Prepares this library, on the module path, to load bundles with
 * {@code ResourceBundle.getBundle(baseName, locale, module)} on behalf of the module that contains them.
 *
 * <p>For a base name such as {@code com.example.Invoice}, the JDK looks for providers of the interface
 * {@code com.example.spi.InvoiceProvider}, which extends {@link java.util.spi.ResourceBundleProvider}. It uses them
 * for a call on behalf of a module only if the module that defines the interface exports its package to this
 * library, the module declares {@code uses} for the interface, and this library does too. This class adds that last
 * declaration at run time, since this library can't know the interfaces in advance, and logs a warning when one of
 * the other two is missing, since the JDK then reports only that the bundle can't be found.</p>
 */
final class JdkProviders
{
    /**
     * Whether each class in a named module has been prepared, so that its warnings are logged once.
     */
    private static final ClassValue<Boolean> PREPARED = new ClassValue<>()
    {
        @Override
        protected Boolean computeValue(Class<?> clazz)
        {
            prepare(clazz.getName(), clazz.getClassLoader());
            return Boolean.TRUE;
        }
    };

    private JdkProviders()
    {
    }

    /**
     * Prepare this library to load the bundles of a class in a named module, the first time it is called for the
     * class.
     *
     * @param clazz The class.
     */
    static void prepare(Class<?> clazz)
    {
        PREPARED.get(clazz);
    }

    /**
     * Prepare this library to load the bundles for a base name through the provider interface the JDK derives from
     * it, if the given class loader can load that interface.
     *
     * @param baseName The base name.
     * @param loader The class loader that can load the provider interface.
     * @return The named module that defines the provider interface, or null if there is none.
     */
    static Module prepare(String baseName, ClassLoader loader)
    {
        int lastDot = baseName.lastIndexOf('.');
        if (0 >= lastDot || null == loader) return null;
        String packageName = baseName.substring(0, lastDot) + ".spi";
        Class<?> service;
        try
        {
            service = Class.forName(packageName + "." + baseName.substring(lastDot + 1) + "Provider", false, loader);
        }
        catch (ClassNotFoundException | LinkageError ex)
        {
            return null;
        }
        Module module = service.getModule();
        if (!module.isNamed()) return null;
        Module library = JdkProviders.class.getModule();
        library.addUses(service);
        if (null != I18N_LOGGER) // Defer logging until initialization is complete
        {
            if (!module.isExported(packageName, library))
            {
                I18N_LOGGER.log(System.Logger.Level.WARNING, "provider.interface.not.exported", module.getName(),
                        packageName, service.getName());
            }
            if (!module.canUse(service))
            {
                I18N_LOGGER.log(System.Logger.Level.WARNING, "provider.interface.not.used", module.getName(),
                        service.getName());
            }
        }
        return module;
    }
}
