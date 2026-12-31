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
import java.lang.ref.WeakReference;
import java.lang.module.Configuration;
import java.lang.module.ModuleDescriptor;
import java.lang.module.ModuleFinder;
import java.lang.module.ModuleReader;
import java.lang.module.ModuleReference;
import java.net.URI;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Locale;
import java.util.MissingResourceException;
import java.util.Optional;
import java.util.ResourceBundle;
import java.util.Set;
import java.util.stream.Stream;
import dev.javai18n.core.Localizable;
import dev.javai18n.core.LocalizationSettings;
import dev.javai18n.core.NamespaceBundleLoader;
import dev.javai18n.core.test.servicemodule.ServiceBundles;
import dev.javai18n.core.test.servicemodule.ServiceGreeter;
import dev.javai18n.core.test.servicemodule.ServiceMessages;
import dev.javai18n.core.test.servicemodule.spi.ServiceGreeterProvider;
import dev.javai18n.core.test.servicepack.PackBundles;
import dev.javai18n.core.test.servicetext.spi.messagesProvider;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Tests a module that provides its bundles through the JDK's provider interfaces, one for a Localizable class and one
 * for a base name in a package that contains only bundle files, and a language pack that provides translations for
 * the first in a module of its own. The modules are defined at run time in a new module layer, from directories that
 * hold copies of the classes and bundle files the tests can change. The tests run on the module path only.
 */
public class TestProvidersInModuleLayer
{
    private static final String MODULE = "servicemodule";

    private static final String PACK_MODULE = "servicepack";

    private static final String PACK_PACKAGE = "dev.javai18n.core.test.servicepack";

    private static final String CLASS_PACKAGE = "dev.javai18n.core.test.servicemodule";

    /**
     * A package that contains only bundle files, no classes.
     */
    private static final String TEXT_PACKAGE = "dev.javai18n.core.test.servicetext";

    private static final String TEXT_BASE_NAME = TEXT_PACKAGE + ".messages";

    @TempDir
    private Path dir;

    @TempDir
    private Path packDir;

    private ClassLoader loader;

    /**
     * Construct the test.
     */
    public TestProvidersInModuleLayer()
    {
    }

    /**
     * Define the module in a new layer, with its classes and bundle files in a temporary directory.
     *
     * @throws IOException if the module's files cannot be written.
     */
    @BeforeEach
    public void setUp() throws IOException
    {
        assumeTrue(getClass().getModule().isNamed(), "Providers are used only on the module path");
        copyClass(ServiceBundles.class);
        copyClass(ServiceGreeter.class);
        copyClass(ServiceMessages.class);
        copyClass(ServiceGreeterProvider.class);
        copyClass(messagesProvider.class);
        write(CLASS_PACKAGE, "ServiceGreeterBundle.json", "{ \"greeting\": \"Hello\" }");
        write(CLASS_PACKAGE, "ServiceGreeterBundle_fr.json", "{ \"greeting\": \"Bonjour\" }");
        write(TEXT_PACKAGE, "messagesBundle.json", "{ \"greeting\": \"first\" }");
        copyClass(PackBundles.class, packDir);
        write(packDir, PACK_PACKAGE, "ServiceGreeterBundle_de.json", "{ \"greeting\": \"Hallo\" }");
        loader = defineModules(true, true, false);
    }

    /**
     * Define the module, and optionally the language pack, in a new layer and return the module's class loader.
     *
     * @param withProviders Whether the module provides its interfaces.
     * @param withUses Whether the module declares {@code uses} for its interfaces.
     * @param withPack Whether the layer also contains the language pack.
     * @return The module's class loader.
     */
    private ClassLoader defineModules(boolean withProviders, boolean withUses, boolean withPack)
    {
        String greeterSpi = ServiceGreeterProvider.class.getPackageName();
        ModuleDescriptor.Builder builder = ModuleDescriptor.newModule(MODULE)
                .requires("dev.javai18n.core")
                .exports(CLASS_PACKAGE)
                .opens(CLASS_PACKAGE, Set.of("dev.javai18n.core"))
                .opens(TEXT_PACKAGE, Set.of("dev.javai18n.core"))
                .exports(messagesProvider.class.getPackageName(), Set.of("dev.javai18n.core"));
        // A language pack implements the interface, so the package is exported to every module.
        builder = withPack ? builder.exports(greeterSpi) : builder.exports(greeterSpi, Set.of("dev.javai18n.core"));
        if (withUses)
        {
            builder.uses(ServiceGreeterProvider.class.getName()).uses(messagesProvider.class.getName());
        }
        if (withProviders)
        {
            builder.provides(ServiceGreeterProvider.class.getName(), List.of(ServiceBundles.class.getName()));
            builder.provides(messagesProvider.class.getName(), List.of(ServiceBundles.class.getName()));
        }
        Map<ModuleDescriptor, Path> modules = new LinkedHashMap<>();
        modules.put(builder.build(), dir);
        if (withPack)
        {
            modules.put(ModuleDescriptor.newModule(PACK_MODULE)
                    .requires("dev.javai18n.core")
                    .requires(MODULE)
                    .opens(PACK_PACKAGE, Set.of("dev.javai18n.core"))
                    .provides(ServiceGreeterProvider.class.getName(), List.of(PackBundles.class.getName()))
                    .build(), packDir);
        }
        Set<String> roots = new HashSet<>();
        modules.keySet().forEach(descriptor -> roots.add(descriptor.name()));
        ModuleLayer parent = getClass().getModule().getLayer();
        Configuration configuration = parent.configuration().resolve(finder(modules), ModuleFinder.of(), roots);
        ModuleLayer layer = parent.defineModulesWithOneLoader(configuration, getClass().getClassLoader());
        return layer.findLoader(MODULE);
    }

    /**
     * Restore the settings.
     */
    @AfterEach
    public void tearDown()
    {
        LocalizationSettings.restoreDefaults();
    }

    /**
     * A Localizable class in another module finds its bundles through that module's provider.
     *
     * @throws Exception if the class cannot be created.
     */
    @Test
    public void testLocalizableInOtherModule() throws Exception
    {
        LocalizationSettings.setFallbackLocaleSource(() -> Locale.ROOT);
        assertEquals("Bonjour", greeter(Locale.FRENCH).getResourceBundle().getString("greeting"));
        assertEquals("Hello", greeter(Locale.JAPANESE).getResourceBundle().getString("greeting"));
    }

    /**
     * NamespaceBundleLoader finds a bundle in a package that contains no classes.
     */
    @Test
    public void testPackageWithOnlyBundles()
    {
        assertEquals("first", text().getString("greeting"));
    }

    /**
     * The JDK caches the bundles, and ResourceBundle.clearCache with the module's class loader clears them, although
     * this library made the call.
     *
     * @throws IOException if the bundle file cannot be changed.
     */
    @Test
    public void testClearCacheByClassLoader() throws IOException
    {
        ResourceBundle first = text();
        write(TEXT_PACKAGE, "messagesBundle.json", "{ \"greeting\": \"second\" }");
        assertSame(first, text());
        ResourceBundle.clearCache(loader);
        assertEquals("second", text().getString("greeting"));
    }

    /**
     * Without providers for its interfaces, a Localizable class in the module and NamespaceBundleLoader find no
     * bundle.
     *
     * @throws Exception if the class cannot be created.
     */
    @Test
    public void testModuleWithoutProvider() throws Exception
    {
        loader = defineModules(false, true, false);
        Localizable greeter = greeter(Locale.ROOT);
        assertThrows(MissingResourceException.class, greeter::getResourceBundle);
        assertThrows(MissingResourceException.class, this::text);
    }

    /**
     * The JDK uses a module's providers for a call on its behalf only if the module declares {@code uses} for the
     * interface, so without that declaration no bundle is found.
     *
     * @throws Exception if the class cannot be created.
     */
    @Test
    public void testModuleWithoutUses() throws Exception
    {
        loader = defineModules(true, false, false);
        Localizable greeter = greeter(Locale.ROOT);
        assertThrows(MissingResourceException.class, greeter::getResourceBundle);
        assertThrows(MissingResourceException.class, this::text);
    }

    /**
     * A language pack in a module of its own provides a translation that the module doesn't have, while the module's
     * own translations and base bundle are still found.
     *
     * @throws Exception if the class cannot be created.
     */
    @Test
    public void testLanguagePack() throws Exception
    {
        loader = defineModules(true, true, true);
        LocalizationSettings.setFallbackLocaleSource(() -> Locale.ROOT);
        assertEquals("Hallo", greeter(Locale.GERMAN).getResourceBundle().getString("greeting"));
        assertEquals("Bonjour", greeter(Locale.FRENCH).getResourceBundle().getString("greeting"));
        assertEquals("Hello", greeter(Locale.JAPANESE).getResourceBundle().getString("greeting"));
    }

    /**
     * A Localizable class in an unnamed module, as when an application is on the class path while this library is on
     * the module path, finds its bundles through its class loader, and so does NamespaceBundleLoader.
     *
     * @throws Exception if the class cannot be created.
     */
    @Test
    public void testLocalizableInUnnamedModule() throws Exception
    {
        ClassLoader unnamed = unnamedLoader(null);
        Class<?> greeterClass = unnamed.loadClass(ServiceGreeter.class.getName());
        assertFalse(greeterClass.getModule().isNamed());
        LocalizationSettings.setFallbackLocaleSource(() -> Locale.ROOT);
        Localizable greeter = (Localizable) greeterClass.getConstructor(Locale.class).newInstance(Locale.FRENCH);
        assertEquals("Bonjour", greeter.getResourceBundle().getString("greeting"));
        assertEquals("first", new NamespaceBundleLoader(TEXT_BASE_NAME).getBundle(Locale.ROOT, unnamed)
                .getString("greeting"));
    }

    /**
     * A module whose class keeps a NamespaceBundleLoader in a static field, and whose bundles the JDK loads through
     * its provider, doesn't keep its class loader from being collected once nothing else refers to the layer.
     *
     * @throws Exception if the class cannot be loaded or called.
     */
    @Test
    public void testLayerCollectedWhenKeptInStaticField() throws Exception
    {
        WeakReference<ClassLoader> layerLoader = loadInNewLayer();
        assertTrue(TestClassLoaderCollection.collected(layerLoader, Duration.ofSeconds(10)),
                "The module's class loader was not collected");
    }

    /**
     * Define the module in a new layer, get a greeting through its class's static NamespaceBundleLoader and drop the
     * layer.
     *
     * @return A weak reference to the module's class loader.
     * @throws Exception if the class cannot be loaded or called.
     */
    private WeakReference<ClassLoader> loadInNewLayer() throws Exception
    {
        ClassLoader layerLoader = defineModules(true, true, false);
        Class<?> messages = layerLoader.loadClass(ServiceMessages.class.getName());
        assertEquals(MODULE, messages.getModule().getName());
        assertEquals("first", messages.getMethod("greeting", Locale.class).invoke(null, Locale.ROOT));
        return new WeakReference<>(layerLoader);
    }

    /**
     * In an unnamed module, a class whose name is the base name but which can't be defined, as when it differs from
     * the base name only in case on a file system that ignores case, doesn't keep the bundle in another format from
     * being found, as on the class path.
     *
     * @throws IOException if the directory's URL cannot be formed.
     */
    @Test
    public void testClassThatCannotBeDefinedInUnnamedModule() throws IOException
    {
        ClassLoader unnamed = unnamedLoader(TEXT_BASE_NAME + "Bundle");
        assertEquals("first", new NamespaceBundleLoader(TEXT_BASE_NAME).getBundle(Locale.ROOT, unnamed)
                .getString("greeting"));
    }

    /**
     * Create a class loader that defines this test's classes in an unnamed module, rather than finding the test
     * module's copies.
     *
     * @param undefinable The name of a class that the class loader fails to define, or null.
     * @return The class loader.
     * @throws IOException if the directory's URL cannot be formed.
     */
    private ClassLoader unnamedLoader(String undefinable) throws IOException
    {
        return new URLClassLoader(new URL[] {dir.toUri().toURL()}, getClass().getClassLoader())
        {
            @Override
            protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException
            {
                if (name.equals(undefinable))
                {
                    throw new NoClassDefFoundError(name + " (wrong name)");
                }
                if (!name.startsWith(CLASS_PACKAGE + ".") && !name.startsWith(TEXT_PACKAGE + "."))
                {
                    return super.loadClass(name, resolve);
                }
                synchronized (getClassLoadingLock(name))
                {
                    Class<?> c = findLoadedClass(name);
                    return (null != c) ? c : findClass(name);
                }
            }
        };
    }

    private ResourceBundle text()
    {
        return new NamespaceBundleLoader(TEXT_BASE_NAME).getBundle(Locale.ROOT, loader);
    }

    private Localizable greeter(Locale locale) throws Exception
    {
        Class<?> greeter = loader.loadClass(ServiceGreeter.class.getName());
        assertEquals(MODULE, greeter.getModule().getName());
        return (Localizable) greeter.getConstructor(Locale.class).newInstance(locale);
    }

    private void copyClass(Class<?> clazz) throws IOException
    {
        copyClass(clazz, dir);
    }

    private void copyClass(Class<?> clazz, Path root) throws IOException
    {
        Path file = root.resolve(clazz.getName().replace('.', '/') + ".class");
        Files.createDirectories(file.getParent());
        try (InputStream in = clazz.getResourceAsStream(clazz.getSimpleName() + ".class"))
        {
            Files.copy(in, file);
        }
    }

    private void write(String packageName, String name, String content) throws IOException
    {
        write(dir, packageName, name, content);
    }

    private void write(Path root, String packageName, String name, String content) throws IOException
    {
        Path file = root.resolve(packageName.replace('.', '/')).resolve(name);
        Files.createDirectories(file.getParent());
        Files.writeString(file, content);
    }

    /**
     * A finder for the modules, each read from its directory, so that changed files are read again.
     */
    private static ModuleFinder finder(Map<ModuleDescriptor, Path> modules)
    {
        Map<String, ModuleReference> references = new HashMap<>();
        modules.forEach((descriptor, root) -> references.put(descriptor.name(), reference(descriptor, root)));
        return new ModuleFinder()
        {
            @Override
            public Optional<ModuleReference> find(String name)
            {
                return Optional.ofNullable(references.get(name));
            }

            @Override
            public Set<ModuleReference> findAll()
            {
                return Set.copyOf(references.values());
            }
        };
    }

    private static ModuleReference reference(ModuleDescriptor descriptor, Path root)
    {
        return new ModuleReference(descriptor, root.toUri())
        {
            @Override
            public ModuleReader open()
            {
                return new ModuleReader()
                {
                    @Override
                    public Optional<URI> find(String name)
                    {
                        Path file = root.resolve(name);
                        return Files.isRegularFile(file) ? Optional.of(file.toUri()) : Optional.empty();
                    }

                    @Override
                    public Stream<String> list() throws IOException
                    {
                        return Files.walk(root).filter(Files::isRegularFile)
                                .map(file -> root.relativize(file).toString().replace('\\', '/'));
                    }

                    @Override
                    public void close()
                    {
                    }
                };
            }
        };
    }
}
