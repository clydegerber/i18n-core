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

import java.io.Serializable;
import java.util.Locale;
import java.util.ResourceBundle;
import dev.javai18n.core.Localizable;
import dev.javai18n.core.LocalizationDelegate;

/**
 * A serializable Localizable that embeds a LocalizationDelegate, as a component of a web framework would.
 */
public class SerializableLocalizable implements Localizable, Serializable
{
    private static final long serialVersionUID = 1L;

    static
    {
        I18NTestModuleRegistrar.ensureRegistered();
    }

    /**
     * The delegate that implements Localizable.
     */
    private final LocalizationDelegate delegate;

    /**
     * Construct a SerializableLocalizable.
     *
     * @param locale The initial locale.
     */
    public SerializableLocalizable(Locale locale)
    {
        delegate = new LocalizationDelegate(this, locale);
    }

    @Override
    public Locale getBundleLocale()
    {
        return delegate.getBundleLocale();
    }

    @Override
    public void setBundleLocale(Locale locale)
    {
        delegate.setBundleLocale(locale);
    }

    @Override
    public Locale[] getAvailableLocales()
    {
        return delegate.getAvailableLocales();
    }

    @Override
    public ResourceBundle getResourceBundle()
    {
        return delegate.getResourceBundle();
    }

    @Override
    public void addLocaleEventListener(LocaleEventListener listener)
    {
        delegate.addLocaleEventListener(listener);
    }

    @Override
    public void removeLocaleEventListener(LocaleEventListener listener)
    {
        delegate.removeLocaleEventListener(listener);
    }
}
