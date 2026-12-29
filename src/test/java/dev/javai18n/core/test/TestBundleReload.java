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
import java.nio.file.attribute.FileTime;
import java.util.ListResourceBundle;
import java.util.Locale;
import java.util.ResourceBundle;
import dev.javai18n.core.AssociativeResourceBundleControl;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeFalse;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Tests that AssociativeResourceBundleControl detects changes to the files its bundles were loaded from,
 * including files named with a suffix, so that bundles cached with a time to live are reloaded. Each test writes
 * its bundles to a temporary directory and sets their modification times explicitly, because file times may
 * have whole-second resolution.
 */
public class TestBundleReload
{
    private static final long LOAD_TIME = System.currentTimeMillis();

    private static final ResourceBundle CACHED = new ListResourceBundle()
    {
        @Override
        protected Object[][] getContents()
        {
            return new Object[0][];
        }
    };

    private static Path write(Path dir, String name, String content, long time) throws IOException
    {
        Path file = Files.writeString(dir.resolve(name), content);
        Files.setLastModifiedTime(file, FileTime.fromMillis(time));
        return file;
    }

    private static boolean needsReload(AssociativeResourceBundleControl control, Path dir, Locale locale,
            String format) throws IOException
    {
        try (URLClassLoader loader = new URLClassLoader(new URL[] { dir.toUri().toURL() }, null))
        {
            return control.needsReload("reload", locale, format, loader, CACHED, LOAD_TIME);
        }
    }

    /**
     * Tests a JSON file named with the default suffix, before and after it changes.
     *
     * @param dir A temporary directory.
     * @throws IOException if a file cannot be written.
     */
    @Test
    public void testSuffixedFile(@TempDir Path dir) throws IOException
    {
        AssociativeResourceBundleControl control = new AssociativeResourceBundleControl();
        write(dir, "reloadBundle_fr.json", "{}", LOAD_TIME - 10000);
        assertFalse(needsReload(control, dir, Locale.FRENCH, "json"));
        write(dir, "reloadBundle_fr.json", "{}", LOAD_TIME + 5000);
        assertTrue(needsReload(control, dir, Locale.FRENCH, "json"));
    }

    /**
     * Tests a properties file named without a suffix, which the control also reads.
     *
     * @param dir A temporary directory.
     * @throws IOException if a file cannot be written.
     */
    @Test
    public void testUnsuffixedFile(@TempDir Path dir) throws IOException
    {
        AssociativeResourceBundleControl control = new AssociativeResourceBundleControl();
        write(dir, "reload.properties", "key=value", LOAD_TIME + 5000);
        assertTrue(needsReload(control, dir, Locale.ROOT, "java.properties"));
    }

    /**
     * Tests an XML file named with a custom suffix.
     *
     * @param dir A temporary directory.
     * @throws IOException if a file cannot be written.
     */
    @Test
    public void testCustomSuffix(@TempDir Path dir) throws IOException
    {
        AssociativeResourceBundleControl control = new AssociativeResourceBundleControl("Strings");
        write(dir, "reloadStrings.xml", "<properties/>", LOAD_TIME + 5000);
        assertTrue(needsReload(control, dir, Locale.ROOT, "xml"));
    }

    /**
     * Tests that the file the bundle was loaded from is checked when files exist under more than one name: a
     * newer file without the suffix does not count when the file with the suffix has not changed.
     *
     * @param dir A temporary directory.
     * @throws IOException if a file cannot be written.
     */
    @Test
    public void testFirstNameWins(@TempDir Path dir) throws IOException
    {
        AssociativeResourceBundleControl control = new AssociativeResourceBundleControl();
        write(dir, "reloadBundle.json", "{}", LOAD_TIME - 10000);
        write(dir, "reload.json", "{}", LOAD_TIME + 5000);
        assertFalse(needsReload(control, dir, Locale.ROOT, "json"));
    }

    /**
     * Tests that a bundle whose file cannot be found does not need reloading, and that null arguments are
     * rejected.
     *
     * @param dir A temporary directory.
     * @throws IOException if the class loader cannot be closed.
     */
    @Test
    public void testMissingFileAndNulls(@TempDir Path dir) throws IOException
    {
        AssociativeResourceBundleControl control = new AssociativeResourceBundleControl();
        assertFalse(needsReload(control, dir, Locale.ROOT, "json"));
        try (URLClassLoader loader = new URLClassLoader(new URL[] { dir.toUri().toURL() }, null))
        {
            assertThrows(NullPointerException.class,
                    () -> control.needsReload("reload", Locale.ROOT, "json", loader, null, LOAD_TIME));
            assertThrows(NullPointerException.class,
                    () -> control.needsReload(null, Locale.ROOT, "json", loader, CACHED, LOAD_TIME));
        }
    }

    /**
     * Tests that ResourceBundle.getBundle reloads a changed JSON bundle named with the suffix when the control
     * gives cached bundles a time to live. A time to live of 0 makes the JDK check on every access. Passing a
     * control to getBundle is not allowed from a named module, so this test runs on the class path only.
     *
     * @param dir A temporary directory.
     * @throws IOException if a file cannot be written.
     */
    @Test
    public void testGetBundleReloads(@TempDir Path dir) throws IOException
    {
        assumeFalse(this.getClass().getModule().isNamed(), "A control can be passed only from an unnamed module");
        AssociativeResourceBundleControl control = new AssociativeResourceBundleControl()
        {
            @Override
            public long getTimeToLive(String baseName, Locale locale)
            {
                return 0;
            }

            @Override
            public Locale getFallbackLocale(String baseName, Locale locale)
            {
                return null;
            }
        };
        write(dir, "reloadBundle.json", "{\"greeting\": \"Hello\"}", LOAD_TIME - 10000);
        try (URLClassLoader loader = new URLClassLoader(new URL[] { dir.toUri().toURL() },
                AssociativeResourceBundleControl.class.getClassLoader()))
        {
            assertEquals("Hello", ResourceBundle.getBundle("reload", Locale.ROOT, loader, control).getString("greeting"));
            write(dir, "reloadBundle.json", "{\"greeting\": \"Hi\"}", System.currentTimeMillis() + 5000);
            assertEquals("Hi", ResourceBundle.getBundle("reload", Locale.ROOT, loader, control).getString("greeting"));
        }
    }
}
