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

import java.util.Locale;
import java.util.ResourceBundle;
import dev.javai18n.core.Localizable;
import dev.javai18n.core.LocalizableLogger;
import dev.javai18n.core.LocalizationDelegate;
import dev.javai18n.core.LocalizationSettings;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Tests the initial and fallback locales from LocalizationSettings. The fallback tests change the JVM's default
 * locale and restore it afterward. They request Japanese, for which no test class has a bundle, and check one key
 * from each format: Java class bundles (LocalizableSuper), properties and XML bundles (LocalizableSub3) and JSON
 * bundles (FallbackLocalizable). Each of those has a base bundle and a French bundle.
 */
public class TestLocalizationSettings
{
    private static final String SUPER_ROOT = "Value for key1 from LocalizableSuperBundle for root locale.";
    private static final String SUPER_FR = "Value for key1 from LocalizableSuperBundle_fr locale.";
    private static final String SUB3_ROOT = "Value for key2 from LocalizableSub3Bundle.properties for root locale.";
    private static final String SUB3_FR = "Value for key2 from LocalizableSub3Bundle_fr.xml.";
    private static final String JSON_ROOT = "Value for key1 from FallbackLocalizableBundle.json for root locale.";
    private static final String JSON_FR = "Value for key1 from FallbackLocalizableBundle_fr.json.";

    private Locale savedDefault;

    /**
     * Save the JVM's default locale and clear the JDK's bundle cache, whose entries depend on the default locale.
     */
    @BeforeEach
    public void setUp()
    {
        savedDefault = Locale.getDefault();
        ResourceBundle.clearCache();
    }

    /**
     * Restore the JVM's default locale and the settings, and clear the JDK's bundle cache.
     */
    @AfterEach
    public void tearDown()
    {
        Locale.setDefault(savedDefault);
        LocalizationSettings.restoreDefaults();
        ResourceBundle.clearCache();
    }

    private static String get(Localizable localizable, Locale locale, String key)
    {
        localizable.setBundleLocale(locale);
        return localizable.getResourceBundle().getString(key);
    }

    private static void assertValues(Locale locale, String superValue, String sub3Value, String jsonValue)
    {
        assertEquals(superValue, get(new LocalizableSuper(), locale, "key1"));
        assertEquals(sub3Value, get(new LocalizableSub3(), locale, "key2"));
        assertEquals(jsonValue, get(new FallbackLocalizable(), locale, "key1"));
    }

    /**
     * Tests that by default bundles fall back to the JVM's default locale, as ResourceBundle.getBundle does.
     */
    @Test
    public void testDefaultFallbackIsJvmDefault()
    {
        Locale.setDefault(Locale.FRENCH);
        assertValues(Locale.JAPANESE, SUPER_FR, SUB3_FR, JSON_FR);
    }

    /**
     * Tests that a fallback locale of ROOT goes straight to the base bundles.
     */
    @Test
    public void testRootFallback()
    {
        Locale.setDefault(Locale.FRENCH);
        LocalizationSettings.setFallbackLocaleSource(() -> Locale.ROOT);
        assertValues(Locale.JAPANESE, SUPER_ROOT, SUB3_ROOT, JSON_ROOT);
    }

    /**
     * Tests that a fallback source returning null means the base bundles.
     */
    @Test
    public void testNullFallbackMeansBaseBundle()
    {
        Locale.setDefault(Locale.FRENCH);
        LocalizationSettings.setFallbackLocaleSource(() -> null);
        assertEquals(Locale.ROOT, LocalizationSettings.getFallbackLocale());
        assertValues(Locale.JAPANESE, SUPER_ROOT, SUB3_ROOT, JSON_ROOT);
    }

    /**
     * Tests that a fallback locale is used in place of the JVM's default locale, here when the JVM's default
     * locale has no bundles.
     */
    @Test
    public void testFallbackLocaleReplacesJvmDefault()
    {
        Locale.setDefault(Locale.ENGLISH);
        LocalizationSettings.setFallbackLocaleSource(() -> Locale.FRENCH);
        assertValues(Locale.JAPANESE, SUPER_FR, SUB3_FR, JSON_FR);
    }

    /**
     * Tests that the root locale gives the base bundles, whatever the fallback locale is.
     */
    @Test
    public void testRootLocaleIgnoresFallback()
    {
        Locale.setDefault(Locale.FRENCH);
        assertValues(Locale.ROOT, SUPER_ROOT, SUB3_ROOT, JSON_ROOT);
        Locale.setDefault(Locale.ENGLISH);
        LocalizationSettings.setFallbackLocaleSource(() -> Locale.FRENCH);
        assertValues(Locale.ROOT, SUPER_ROOT, SUB3_ROOT, JSON_ROOT);
    }

    /**
     * Tests that a fallback locale with no bundles leads to the base bundles, not the JVM's default locale.
     */
    @Test
    public void testFallbackLocaleWithoutBundles()
    {
        Locale.setDefault(Locale.FRENCH);
        LocalizationSettings.setFallbackLocaleSource(() -> Locale.GERMAN);
        assertValues(Locale.JAPANESE, SUPER_ROOT, SUB3_ROOT, JSON_ROOT);
    }

    /**
     * Tests that the fallback locale does not affect a locale that has bundles of its own, or one whose parent
     * locale does.
     */
    @Test
    public void testFallbackDoesNotAffectSupportedLocales()
    {
        Locale.setDefault(Locale.ENGLISH);
        LocalizationSettings.setFallbackLocaleSource(() -> Locale.ROOT);
        assertValues(Locale.FRENCH, SUPER_FR, SUB3_FR, JSON_FR);
        assertValues(Locale.CANADA_FRENCH, SUPER_FR, SUB3_FR, JSON_FR);
    }

    /**
     * Tests the initial locale source, including a source that returns null.
     */
    @Test
    public void testInitialLocaleSource()
    {
        assertEquals(Locale.getDefault(), new LocalizableSuper().getBundleLocale());
        LocalizationSettings.setInitialLocaleSource(() -> Locale.FRENCH);
        assertEquals(Locale.FRENCH, new LocalizableSuper().getBundleLocale());
        assertEquals(SUPER_FR, new LocalizableSuper().getResourceBundle().getString("key1"));
        LocalizationSettings.setInitialLocaleSource(() -> null);
        assertEquals(Locale.getDefault(), new LocalizableSuper().getBundleLocale());
    }

    /**
     * Tests that a locale given to the constructor is used in place of the initial locale source, and that null is
     * rejected.
     */
    @Test
    public void testConstructorLocale()
    {
        LocalizationSettings.setInitialLocaleSource(() -> Locale.GERMAN);
        FallbackLocalizable localizable = new FallbackLocalizable(Locale.FRENCH);
        assertEquals(Locale.FRENCH, localizable.getBundleLocale());
        assertEquals(JSON_FR, localizable.getResourceBundle().getString("key1"));
        assertEquals(Locale.FRENCH, new LocalizationDelegate(localizable, Locale.FRENCH).getBundleLocale());
        assertThrows(NullPointerException.class, () -> new FallbackLocalizable(null));
        assertThrows(NullPointerException.class, () -> new LocalizationDelegate(localizable, null));
    }

    /**
     * Tests that a logger starts with the JVM's default locale whatever the initial locale source.
     */
    @Test
    public void testLoggerIgnoresInitialLocaleSource()
    {
        Locale.setDefault(Locale.ENGLISH);
        LocalizationSettings.setInitialLocaleSource(() -> Locale.FRENCH);
        assertEquals(Locale.ENGLISH,
                LocalizableLogger.createLocalizableLogger("dev.javai18n.core.test.settings").getBundleLocale());
    }

    /**
     * Tests that null sources are rejected and that restoreDefaults restores both sources.
     */
    @Test
    public void testNullSourcesAndRestore()
    {
        assertThrows(NullPointerException.class, () -> LocalizationSettings.setInitialLocaleSource(null));
        assertThrows(NullPointerException.class, () -> LocalizationSettings.setFallbackLocaleSource(null));
        LocalizationSettings.setInitialLocaleSource(() -> Locale.FRENCH);
        LocalizationSettings.setFallbackLocaleSource(() -> Locale.ROOT);
        LocalizationSettings.restoreDefaults();
        assertEquals(Locale.getDefault(), LocalizationSettings.getInitialLocale());
        assertEquals(Locale.getDefault(), LocalizationSettings.getFallbackLocale());
    }
}
