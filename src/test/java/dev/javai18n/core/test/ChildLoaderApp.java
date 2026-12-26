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

import java.lang.reflect.InvocationTargetException;
import java.net.MalformedURLException;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Path;
import java.util.Locale;
import java.util.ResourceBundle;

/**
 * A program run in a separate JVM by TestChildClassLoader. It loads ChildLoaderLocalizable with a class loader
 * of its own, the way an application server or a Spring Boot executable jar loads an application and its
 * libraries, and prints the value of the key "greeting" from the object's bundle, or the exception that the
 * lookup threw.
 *
 * <p>It refers to the library only by name, through reflection, so that it runs whether or not the library is
 * on the application class path.</p>
 */
public final class ChildLoaderApp
{
    private static final String TEST_PACKAGE = ChildLoaderApp.class.getPackageName() + ".";

    private ChildLoaderApp()
    {
    }

    /**
     * Load ChildLoaderLocalizable and print its greeting.
     *
     * @param args The mode followed by the class path entries of the new class loader. In the mode
     *             {@code isolated}, the new loader's parent is the platform class loader, so the library, its
     *             dependencies and the test classes must all be among the entries, as in an executable jar or
     *             a web application. In the mode {@code shared}, the library is on the application class path
     *             and the new loader loads only the test classes itself, as when an application server shares
     *             one copy of a library among applications.
     * @throws Exception if the class loader cannot be built or the class cannot be loaded.
     */
    public static void main(String[] args) throws Exception
    {
        URL[] urls = new URL[args.length - 1];
        for (int i = 1; i < args.length; i++)
        {
            urls[i - 1] = Path.of(args[i]).toUri().toURL();
        }
        try (URLClassLoader loader = "shared".equals(args[0]) ? new TestClassesFirstLoader(urls)
                : new URLClassLoader(urls, ClassLoader.getPlatformClassLoader()))
        {
            System.out.println(greeting(loader));
        }
    }

    private static String greeting(ClassLoader loader) throws ReflectiveOperationException
    {
        Class<?> clazz = loader.loadClass(TEST_PACKAGE + "ChildLoaderLocalizable");
        try
        {
            Object localizable = clazz.getDeclaredConstructor().newInstance();
            clazz.getMethod("setBundleLocale", Locale.class).invoke(localizable, Locale.ROOT);
            ResourceBundle bundle = (ResourceBundle) clazz.getMethod("getResourceBundle").invoke(localizable);
            return bundle.getString("greeting");
        }
        catch (InvocationTargetException e)
        {
            return e.getCause().getClass().getName() + ": " + e.getCause().getMessage();
        }
    }

    /**
     * A class loader that loads the test classes itself before asking its parent, the application class
     * loader, so that they belong to its unnamed module while the library's classes belong to the parent's.
     */
    private static final class TestClassesFirstLoader extends URLClassLoader
    {
        TestClassesFirstLoader(URL[] urls) throws MalformedURLException
        {
            super(urls, ClassLoader.getSystemClassLoader());
        }

        @Override
        protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException
        {
            synchronized (getClassLoadingLock(name))
            {
                Class<?> clazz = findLoadedClass(name);
                if (null == clazz && name.startsWith(TEST_PACKAGE))
                {
                    try
                    {
                        clazz = findClass(name);
                    }
                    catch (ClassNotFoundException e)
                    {
                        clazz = null;
                    }
                }
                if (null == clazz)
                {
                    return super.loadClass(name, resolve);
                }
                if (resolve)
                {
                    resolveClass(clazz);
                }
                return clazz;
            }
        }
    }
}
