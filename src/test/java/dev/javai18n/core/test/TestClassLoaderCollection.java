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
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Locale;
import dev.javai18n.core.NamespaceBundleLoader;
import dev.javai18n.core.test.collect.Greetings;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Tests that a NamespaceBundleLoader kept as its documentation recommends, in a static field of a class that the
 * same class loader loads, doesn't keep that class loader from being collected, and that one kept elsewhere does.
 * The class loader stands for a web application's or a plugin's, which is dropped when it is undeployed. On the
 * module path, its classes are in an unnamed module.
 */
public class TestClassLoaderCollection
{
    /**
     * The package of the class that keeps a NamespaceBundleLoader, and of its bundles.
     */
    private static final String PACKAGE = Greetings.class.getPackageName();

    /**
     * How long to wait for a class loader to be collected.
     */
    private static final Duration COLLECTION_TIMEOUT = Duration.ofSeconds(10);

    /**
     * How long to check that a class loader is not collected.
     */
    private static final Duration RETENTION_CHECK = Duration.ofSeconds(1);

    /**
     * The directory that the class loader reads the class and its bundles from.
     */
    @TempDir
    private Path dir;

    /**
     * A NamespaceBundleLoader kept outside the class loader it loads from.
     */
    private NamespaceBundleLoader outside;

    /**
     * Construct the test.
     */
    public TestClassLoaderCollection()
    {
    }

    /**
     * Copy the class and write its bundles into the directory.
     *
     * @throws IOException if the files cannot be written.
     */
    @BeforeEach
    public void setUp() throws IOException
    {
        Path packageDir = dir.resolve(PACKAGE.replace('.', '/'));
        Files.createDirectories(packageDir);
        try (InputStream in = Greetings.class.getResourceAsStream(Greetings.class.getSimpleName() + ".class"))
        {
            Files.copy(in, packageDir.resolve(Greetings.class.getSimpleName() + ".class"));
        }
        Files.writeString(packageDir.resolve("messagesBundle.json"), "{ \"greeting\": \"Hello\" }");
        Files.writeString(packageDir.resolve("messagesBundle_fr.json"), "{ \"greeting\": \"Bonjour\" }");
    }

    /**
     * A class loader whose class keeps a NamespaceBundleLoader in a static field is collected once nothing else
     * refers to it.
     *
     * @throws Exception if the class cannot be loaded or called.
     */
    @Test
    public void testCollectedWhenKeptInStaticField() throws Exception
    {
        WeakReference<ClassLoader> loader = loadInStaticField();
        assertTrue(collected(loader, COLLECTION_TIMEOUT), "The class loader was not collected");
    }

    /**
     * A NamespaceBundleLoader kept outside a class loader keeps it from being collected until the NamespaceBundleLoader
     * is dropped.
     *
     * @throws Exception if the class loader cannot be created.
     */
    @Test
    public void testKeptWhileHeldFromOutside() throws Exception
    {
        outside = new NamespaceBundleLoader(PACKAGE + ".messages");
        WeakReference<ClassLoader> loader = loadFromOutside();
        assertFalse(collected(loader, RETENTION_CHECK), "The class loader was collected while still referred to");
        outside = null;
        assertTrue(collected(loader, COLLECTION_TIMEOUT), "The class loader was not collected");
    }

    /**
     * Load the class in a class loader of its own, get a greeting through its static NamespaceBundleLoader and drop
     * the class loader.
     *
     * @return A weak reference to the class loader.
     * @throws Exception if the class cannot be loaded or called.
     */
    private WeakReference<ClassLoader> loadInStaticField() throws Exception
    {
        try (URLClassLoader loader = newClassLoader())
        {
            Class<?> greetings = loader.loadClass(Greetings.class.getName());
            assertSame(loader, greetings.getClassLoader());
            assertEquals("Bonjour", greetings.getMethod("greeting", Locale.class).invoke(null, Locale.FRENCH));
            return new WeakReference<>(loader);
        }
    }

    /**
     * Get a greeting from a class loader of its own through the NamespaceBundleLoader kept in this test, and drop
     * the class loader.
     *
     * @return A weak reference to the class loader.
     * @throws IOException if the class loader cannot be closed.
     */
    private WeakReference<ClassLoader> loadFromOutside() throws IOException
    {
        try (URLClassLoader loader = newClassLoader())
        {
            assertEquals("Bonjour", outside.getBundle(Locale.FRENCH, loader).getString("greeting"));
            return new WeakReference<>(loader);
        }
    }

    /**
     * Create a class loader that defines the classes in the package itself, from the directory, rather than finding
     * this test's copies.
     *
     * @return The class loader.
     * @throws IOException if the directory's URL cannot be formed.
     */
    private URLClassLoader newClassLoader() throws IOException
    {
        return new URLClassLoader(new URL[] {dir.toUri().toURL()}, getClass().getClassLoader())
        {
            @Override
            protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException
            {
                if (!name.startsWith(PACKAGE + "."))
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

    /**
     * Request garbage collection until the reference is cleared or the time runs out.
     *
     * @param reference The reference.
     * @param timeout How long to wait.
     * @return Whether the reference was cleared.
     * @throws InterruptedException if the thread is interrupted while waiting.
     */
    static boolean collected(WeakReference<?> reference, Duration timeout) throws InterruptedException
    {
        long deadline = System.nanoTime() + timeout.toNanos();
        while (null != reference.get())
        {
            if (System.nanoTime() - deadline > 0) return false;
            System.gc();
            Thread.sleep(10);
        }
        return true;
    }
}
