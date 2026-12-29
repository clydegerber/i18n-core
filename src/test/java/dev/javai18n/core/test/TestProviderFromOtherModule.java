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
package dev.javai18n.core.test;

import java.io.IOException;
import java.io.InputStream;
import java.lang.module.Configuration;
import java.lang.module.ModuleFinder;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.ResourceBundle;
import java.util.Set;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;
import dev.javai18n.core.test.othermodule.OtherModuleCaller;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assumptions.assumeTrue;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Tests that this module's provider, a subclass of AssociativeResourceBundleProvider, reads bundles from this module
 * when ResourceBundle.getBundle is called from another module, as it is when a framework such as Spring calls it.
 *
 * <p>The other module is an automatic module, as Spring's jars are, defined at run time in a new module layer from
 * a jar that contains a copy of {@link OtherModuleCaller}. An automatic module can use any service, so the JDK asks
 * this module's provider for the bundles. This module exports the package of its provider interfaces so that the
 * JDK can access them from the other module. The test runs on the module path only.</p>
 */
public class TestProviderFromOtherModule
{
    private static final String OTHER_MODULE = "othermodule";

    /**
     * Tests Java class, properties, XML and JSON bundles loaded by a call from another module.
     *
     * @param dir A temporary directory for the other module's jar.
     * @throws Exception if the other module cannot be created or its method cannot be called.
     */
    @Test
    public void testGetBundleFromAnotherModule(@TempDir Path dir) throws Exception
    {
        Module testModule = getClass().getModule();
        assumeTrue(testModule.isNamed(), "Providers are used only on the module path");
        I18NTestModuleRegistrar.ensureRegistered();
        Method getBundle = otherModuleCaller(dir).getMethod("getBundle", String.class, Locale.class);
        assertEquals("Value for key1 from LocalizableSuperBundle for root locale.",
                bundle(getBundle, "dev.javai18n.core.test.LocalizableSuper", Locale.ROOT).getString("key1"));
        assertEquals("Value for key1 from LocalizableSuperBundle_fr locale.",
                bundle(getBundle, "dev.javai18n.core.test.LocalizableSuper", Locale.FRENCH).getString("key1"));
        assertEquals("Value for key2 from LocalizableSub3Bundle.properties for root locale.",
                bundle(getBundle, "dev.javai18n.core.test.LocalizableSub3", Locale.ROOT).getString("key2"));
        assertEquals("Value for key2 from LocalizableSub3Bundle_fr.xml.",
                bundle(getBundle, "dev.javai18n.core.test.LocalizableSub3", Locale.FRENCH).getString("key2"));
        assertEquals("value1",
                bundle(getBundle, "dev.javai18n.core.test.JsonProperties", Locale.ROOT).getString("key1"));
    }

    private static ResourceBundle bundle(Method getBundle, String baseName, Locale locale) throws Exception
    {
        return (ResourceBundle) getBundle.invoke(null, baseName, locale);
    }

    /**
     * Define the other module in a new layer and return its copy of OtherModuleCaller.
     */
    private Class<?> otherModuleCaller(Path dir) throws IOException, ClassNotFoundException
    {
        Path jar = dir.resolve(OTHER_MODULE + ".jar");
        String entry = OtherModuleCaller.class.getName().replace('.', '/') + ".class";
        try (InputStream in = OtherModuleCaller.class.getResourceAsStream("OtherModuleCaller.class");
             JarOutputStream out = new JarOutputStream(Files.newOutputStream(jar)))
        {
            out.putNextEntry(new JarEntry(entry));
            in.transferTo(out);
            out.closeEntry();
        }
        ModuleLayer parent = getClass().getModule().getLayer();
        Configuration configuration = parent.configuration()
                .resolve(ModuleFinder.of(jar), ModuleFinder.of(), Set.of(OTHER_MODULE));
        ModuleLayer layer = parent.defineModulesWithOneLoader(configuration, getClass().getClassLoader());
        Class<?> caller = layer.findLoader(OTHER_MODULE).loadClass(OtherModuleCaller.class.getName());
        assertEquals(OTHER_MODULE, caller.getModule().getName());
        assertNotEquals(getClass().getModule(), caller.getModule());
        return caller;
    }
}
