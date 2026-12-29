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

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.NotSerializableException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import dev.javai18n.core.Localizable.LocaleEvent;
import dev.javai18n.core.Localizable.LocaleEventListener;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import org.junit.jupiter.api.Test;

/**
 * Tests serializing a Localizable that embeds a LocalizationDelegate. Each test pins its locale.
 */
public class TestSerialization
{
    /**
     * A serializable listener that records the locale of each event's source.
     */
    static class RecordingListener implements LocaleEventListener, Serializable
    {
        private static final long serialVersionUID = 1L;

        final List<Locale> locales = new ArrayList<>();

        @Override
        public void processLocaleEvent(LocaleEvent event)
        {
            locales.add(((SerializableLocalizable) event.getSource()).getBundleLocale());
        }
    }

    /**
     * A holder that serializes a Localizable and its listener together, as a session would.
     */
    static class Holder implements Serializable
    {
        private static final long serialVersionUID = 1L;

        final SerializableLocalizable localizable;

        final RecordingListener listener;

        Holder(SerializableLocalizable localizable, RecordingListener listener)
        {
            this.localizable = localizable;
            this.listener = listener;
        }
    }

    @SuppressWarnings("unchecked")
    private static <T> T roundTrip(T object) throws IOException, ClassNotFoundException
    {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ObjectOutputStream out = new ObjectOutputStream(bytes))
        {
            out.writeObject(object);
        }
        try (ObjectInputStream in = new ObjectInputStream(new ByteArrayInputStream(bytes.toByteArray())))
        {
            return (T) in.readObject();
        }
    }

    /**
     * Tests that a deserialized object keeps its locale and loads its bundle again.
     *
     * @throws Exception if serialization fails.
     */
    @Test
    public void testLocaleAndBundle() throws Exception
    {
        SerializableLocalizable original = new SerializableLocalizable(Locale.FRENCH);
        assertEquals("Bonjour", original.getResourceBundle().getString("greeting"));
        SerializableLocalizable copy = roundTrip(original);
        assertEquals(Locale.FRENCH, copy.getBundleLocale());
        assertEquals("Bonjour", copy.getResourceBundle().getString("greeting"));
        copy.setBundleLocale(Locale.ROOT);
        assertEquals("Hello", copy.getResourceBundle().getString("greeting"));
        assertEquals("Bonjour", original.getResourceBundle().getString("greeting"));
    }

    /**
     * Tests that a serializable listener is kept, and that events after deserialization come from the deserialized
     * object.
     *
     * @throws Exception if serialization fails.
     */
    @Test
    public void testListenersKept() throws Exception
    {
        SerializableLocalizable localizable = new SerializableLocalizable(Locale.ROOT);
        RecordingListener listener = new RecordingListener();
        localizable.addLocaleEventListener(listener);
        localizable.setBundleLocale(Locale.FRENCH);
        Holder copy = roundTrip(new Holder(localizable, listener));
        copy.localizable.setBundleLocale(Locale.ROOT);
        assertEquals(List.of(Locale.FRENCH, Locale.ROOT), copy.listener.locales);
        assertEquals(List.of(Locale.FRENCH), listener.locales);
    }

    /**
     * Tests that a lambda cast to an intersection type with Serializable is kept.
     *
     * @throws Exception if serialization fails.
     */
    @Test
    public void testSerializableLambda() throws Exception
    {
        SerializableLocalizable localizable = new SerializableLocalizable(Locale.ROOT);
        localizable.addLocaleEventListener((LocaleEventListener & Serializable) event ->
        {
            throw new IllegalStateException("notified " + ((SerializableLocalizable) event.getSource()).getBundleLocale());
        });
        SerializableLocalizable copy = roundTrip(localizable);
        IllegalStateException e = assertThrows(IllegalStateException.class, () -> copy.setBundleLocale(Locale.FRENCH));
        assertEquals("notified fr", e.getMessage());
    }

    /**
     * Tests that a listener that is not serializable makes serialization fail rather than being dropped.
     */
    @Test
    public void testNonSerializableListener()
    {
        SerializableLocalizable localizable = new SerializableLocalizable(Locale.ROOT);
        localizable.addLocaleEventListener(event -> { });
        assertThrows(NotSerializableException.class, () -> roundTrip(localizable));
    }
}
