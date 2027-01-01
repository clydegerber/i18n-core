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

import dev.javai18n.core.AssociativeResourceBundleProvider;
import dev.javai18n.core.test.pack.PackBundles;
import java.util.Locale;
import java.util.ResourceBundle;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * Tests a provider that reads bundles from a package of its own, as a language pack's provider does.
 */
public class TestProviderBundlePackage
{
    /**
     * Construct the test.
     */
    public TestProviderBundlePackage()
    {
    }

    /**
     * A bundle for a base name in another package is read from the provider's package, by its simple name.
     */
    @Test
    public void testReadsFromItsPackage()
    {
        ResourceBundle bundle = new PackBundles().getBundle("com.example.app.Greeter", Locale.FRENCH);
        assertEquals("Bonjour du paquet", bundle.getString("greeting"));
    }

    /**
     * A base name without a package is read from the provider's package too.
     */
    @Test
    public void testBaseNameWithoutPackage()
    {
        assertEquals("Bonjour du paquet",
                new PackBundles().getBundle("Greeter", Locale.FRENCH).getString("greeting"));
    }

    /**
     * The provider finds only what its package contains, so other locales come from elsewhere.
     */
    @Test
    public void testOnlyItsTranslations()
    {
        assertNull(new PackBundles().getBundle("com.example.app.Greeter", Locale.ROOT));
        assertNull(new PackBundles().getBundle("com.example.app.Greeter", Locale.GERMAN));
    }

    /**
     * Without a package, a provider reads the bundle from the package of the base name.
     */
    @Test
    public void testWithoutPackage()
    {
        AssociativeResourceBundleProvider provider = new AssociativeResourceBundleProvider("Bundle", null)
        {
        };
        assertNull(provider.getBundle("com.example.app.Greeter", Locale.FRENCH));
        assertEquals("Bonjour du paquet",
                provider.getBundle("dev.javai18n.core.test.pack.Greeter", Locale.FRENCH).getString("greeting"));
    }
}
