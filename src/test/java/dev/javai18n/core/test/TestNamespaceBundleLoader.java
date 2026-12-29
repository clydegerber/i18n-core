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
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.MissingResourceException;
import java.util.ResourceBundle;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import dev.javai18n.core.AssociativeResourceBundleControl;
import dev.javai18n.core.LocalizationSettings;
import dev.javai18n.core.NamespaceBundleLoader;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeFalse;
import static org.junit.jupiter.api.Assumptions.assumeTrue;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Tests NamespaceBundleLoader, on a JVM whose default locale is German. On the module path, the test module provides
 * the bundles' provider interface without declaring that it uses it.
 */
public class TestNamespaceBundleLoader
{
    /**
     * The base name of the test bundles: messages.json, messagesBundle_fr.xml and messages_de.properties.
     */
    private static final String BASE_NAME = "dev.javai18n.core.test.messages";

    /**
     * The loader under test.
     */
    private static final NamespaceBundleLoader MESSAGES = new NamespaceBundleLoader(BASE_NAME);

    /**
     * The JVM's default locale before each test.
     */
    private Locale savedDefault;

    /**
     * Construct the test.
     */
    public TestNamespaceBundleLoader()
    {
    }

    /**
     * Make German the JVM's default locale.
     */
    @BeforeEach
    public void setUp()
    {
        savedDefault = Locale.getDefault();
        Locale.setDefault(Locale.GERMANY);
    }

    /**
     * Restore the JVM's default locale and the localization settings.
     */
    @AfterEach
    public void tearDown()
    {
        Locale.setDefault(savedDefault);
        LocalizationSettings.restoreDefaults();
    }

    /**
     * Each locale's bundle is found in its own format, with the base bundle as its parent.
     */
    @Test
    public void testEachFormat()
    {
        ResourceBundle french = MESSAGES.getBundle(Locale.FRENCH);
        assertEquals("Bonjour", french.getString("greeting"));
        assertArrayEquals(new String[] {"rouge", "vert", "bleu"}, french.getStringArray("colors"));
        ResourceBundle german = MESSAGES.getBundle(Locale.GERMAN);
        assertEquals("Hallo", german.getString("greeting"));
        assertArrayEquals(new String[] {"red", "green", "blue"}, german.getStringArray("colors"));
        assertEquals("Hello", MESSAGES.getBundle(Locale.ROOT).getString("greeting"));
    }

    /**
     * By default a locale without a bundle falls back to the JVM's default locale, as ResourceBundle.getBundle does.
     */
    @Test
    public void testDefaultFallback()
    {
        assertEquals("Hallo", MESSAGES.getBundle(Locale.JAPANESE).getString("greeting"));
    }

    /**
     * A fallback locale of Locale.ROOT gives the base bundle.
     */
    @Test
    public void testFallbackToBaseBundle()
    {
        LocalizationSettings.setFallbackLocaleSource(() -> Locale.ROOT);
        assertEquals("Hello", MESSAGES.getBundle(Locale.JAPANESE).getString("greeting"));
        assertEquals("Bonjour", MESSAGES.getBundle(Locale.CANADA_FRENCH).getString("greeting"));
    }

    /**
     * Asking for Locale.ROOT gives the base bundle, whatever the fallback locale is.
     */
    @Test
    public void testRootLocale()
    {
        LocalizationSettings.setFallbackLocaleSource(() -> Locale.FRENCH);
        assertEquals("Hello", MESSAGES.getBundle(Locale.ROOT).getString("greeting"));
    }

    /**
     * Another fallback locale gives that locale's bundle.
     */
    @Test
    public void testFallbackLocale()
    {
        LocalizationSettings.setFallbackLocaleSource(() -> Locale.FRENCH);
        assertEquals("Bonjour", MESSAGES.getBundle(Locale.JAPANESE).getString("greeting"));
    }

    /**
     * A loader's own fallback locale source is used instead of the one in LocalizationSettings, and is read at each
     * lookup; a source that returns null falls back to the base bundle.
     */
    @Test
    public void testOwnFallbackLocale()
    {
        LocalizationSettings.setFallbackLocaleSource(() -> Locale.ROOT);
        AtomicReference<Locale> fallback = new AtomicReference<>(Locale.FRENCH);
        NamespaceBundleLoader own = new NamespaceBundleLoader(BASE_NAME, null, fallback::get);
        assertEquals("Bonjour", own.getBundle(Locale.JAPANESE).getString("greeting"));
        fallback.set(Locale.GERMAN);
        assertEquals("Hallo", own.getBundle(Locale.JAPANESE).getString("greeting"));
        fallback.set(null);
        assertEquals("Hello", own.getBundle(Locale.JAPANESE).getString("greeting"));
        assertEquals("Bonjour", own.getBundle(Locale.CANADA_FRENCH).getString("greeting"));
    }

    /**
     * On the class path, a loader's own control loads its bundles, and the control's fallback locale doesn't change
     * which bundle is used.
     */
    @Test
    public void testOwnControl()
    {
        assumeFalse(getClass().getModule().isNamed(), "A control can be passed only on the class path");
        AtomicInteger calls = new AtomicInteger();
        AssociativeResourceBundleControl control = new AssociativeResourceBundleControl()
        {
            @Override
            public ResourceBundle newBundle(String baseName, Locale locale, String format, ClassLoader loader,
                    boolean reload) throws IllegalAccessException, InstantiationException, IOException
            {
                calls.incrementAndGet();
                return super.newBundle(baseName, locale, format, loader, reload);
            }

            @Override
            public Locale getFallbackLocale(String baseName, Locale locale)
            {
                return Locale.FRENCH.equals(locale) ? null : Locale.FRENCH;
            }
        };
        NamespaceBundleLoader own = new NamespaceBundleLoader(BASE_NAME, control, () -> Locale.ROOT);
        assertEquals("Hello", own.getBundle(Locale.JAPANESE).getString("greeting"));
        assertEquals("Hallo", own.getBundle(Locale.GERMAN).getString("greeting"));
        assertTrue(0 < calls.get(), "The loader's own control was not used");
    }

    /**
     * On the module path, a loader's own control isn't used, and the module's provider loads the bundles.
     */
    @Test
    public void testControlNotUsedOnModulePath()
    {
        assumeTrue(getClass().getModule().isNamed(), "The control is used on the class path");
        AssociativeResourceBundleControl control = new AssociativeResourceBundleControl()
        {
            @Override
            public ResourceBundle newBundle(String baseName, Locale locale, String format, ClassLoader loader,
                    boolean reload)
            {
                throw new IllegalStateException("The control was used on the module path");
            }
        };
        NamespaceBundleLoader own = new NamespaceBundleLoader(BASE_NAME, control, null);
        ResourceBundle french = own.getBundle(Locale.FRENCH);
        assertEquals("Bonjour", french.getString("greeting"));
        assertArrayEquals(new String[] {"rouge", "vert", "bleu"}, french.getStringArray("colors"));
    }

    /**
     * A base name with no bundles throws MissingResourceException.
     */
    @Test
    public void testMissingBundle()
    {
        NamespaceBundleLoader missing = new NamespaceBundleLoader("dev.javai18n.core.test.nothing");
        assertThrows(MissingResourceException.class, () -> missing.getBundle(Locale.FRENCH));
    }

    /**
     * Null arguments are rejected.
     */
    @Test
    public void testNullArguments()
    {
        assertThrows(NullPointerException.class, () -> new NamespaceBundleLoader(null));
        assertThrows(NullPointerException.class, () -> new NamespaceBundleLoader(null, null, null));
        assertThrows(NullPointerException.class, () -> MESSAGES.getBundle(null));
        assertThrows(NullPointerException.class, () -> MESSAGES.getBundle(Locale.FRENCH, null));
    }

    /**
     * On the class path, a plain getBundle call for the same base name in the same class loader, which the JDK
     * caches under the same key apart from the control, neither sees these bundles nor changes them.
     */
    @Test
    public void testSeparateFromPlainLookup()
    {
        assumeFalse(getClass().getModule().isNamed(), "A control can be passed only on the class path");
        ClassLoader loader = getClass().getClassLoader();
        ResourceBundle plain = ResourceBundle.getBundle(BASE_NAME, Locale.GERMAN, loader,
                ResourceBundle.Control.getControl(ResourceBundle.Control.FORMAT_DEFAULT));
        assertEquals("Hallo", plain.getString("greeting"));
        assertThrows(MissingResourceException.class, () -> plain.getStringArray("colors"));
        ResourceBundle german = MESSAGES.getBundle(Locale.GERMAN, loader);
        assertArrayEquals(new String[] {"red", "green", "blue"}, german.getStringArray("colors"));
    }

    /**
     * On the class path, bundles are found in the given class loader, or by default in the thread's context class
     * loader, as in a web application.
     *
     * @param dir A directory for the other class loader's bundle.
     * @throws Exception if the bundle can't be written or the class loader can't be closed.
     */
    @Test
    public void testOtherClassLoader(@TempDir Path dir) throws Exception
    {
        assumeFalse(getClass().getModule().isNamed(), "Class loaders matter only on the class path");
        Path bundle = dir.resolve("nsother/stringsBundle.json");
        Files.createDirectories(bundle.getParent());
        Files.writeString(bundle, "{ \"greeting\": \"Hello from another class loader\" }");
        NamespaceBundleLoader strings = new NamespaceBundleLoader("nsother.strings");
        try (URLClassLoader other = new URLClassLoader(new URL[] {dir.toUri().toURL()}, getClass().getClassLoader()))
        {
            assertEquals("Hello from another class loader",
                    strings.getBundle(Locale.ROOT, other).getString("greeting"));
            assertThrows(MissingResourceException.class,
                    () -> strings.getBundle(Locale.ROOT, getClass().getClassLoader()));
            Thread thread = Thread.currentThread();
            ClassLoader saved = thread.getContextClassLoader();
            thread.setContextClassLoader(other);
            try
            {
                assertEquals("Hello from another class loader", strings.getBundle(Locale.ROOT).getString("greeting"));
            }
            finally
            {
                thread.setContextClassLoader(saved);
            }
        }
    }
}
