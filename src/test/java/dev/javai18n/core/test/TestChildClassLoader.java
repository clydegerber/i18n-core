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

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeFalse;
import org.junit.jupiter.api.Test;

/**
 * Tests that, on the class path, a Localizable finds its JSON bundle when it is loaded by a class loader other
 * than the application class loader. The JDK looks for ResourceBundleControlProviders only on the application
 * class path, so a library that relies on its provider cannot read JSON or XML bundles in an executable jar
 * or a web application, whose libraries are loaded by a class loader of their own. Each test runs
 * ChildLoaderApp in a new JVM whose application class path does not include what that test needs to be
 * loaded elsewhere.
 */
public class TestChildClassLoader
{
    private static final String GREETING =
            "Value for greeting from ChildLoaderLocalizableBundle.json for root locale.";

    /**
     * Tests a Localizable loaded, together with the library and Jackson, by a class loader whose parent is the
     * platform class loader, as in a Spring Boot executable jar or a web application's WEB-INF/lib.
     *
     * @throws Exception if the child JVM cannot be run.
     */
    @Test
    public void testLibraryInChildLoader() throws Exception
    {
        assumeFalse(this.getClass().getModule().isNamed(), "Class loaders matter only on the class path");
        List<String> loaderPath = new ArrayList<>(libraryPath());
        loaderPath.add(location(ChildLoaderApp.class));
        assertEquals(List.of(GREETING), runApp(List.of(location(ChildLoaderApp.class)), "isolated", loaderPath));
    }

    /**
     * Tests a Localizable loaded by a class loader of its own while the library is on the application class
     * path, as when an application server shares one copy of the library among applications.
     *
     * @throws Exception if the child JVM cannot be run.
     */
    @Test
    public void testLibraryInParentLoader() throws Exception
    {
        assumeFalse(this.getClass().getModule().isNamed(), "Class loaders matter only on the class path");
        List<String> classPath = new ArrayList<>(libraryPath());
        classPath.add(location(ChildLoaderApp.class));
        assertEquals(List.of(GREETING), runApp(classPath, "shared", List.of(location(ChildLoaderApp.class))));
    }

    /**
     * The locations of the library and of the Jackson jars it needs to read JSON bundles. The classes are
     * named as strings because the test module does not read Jackson.
     */
    private static List<String> libraryPath() throws ClassNotFoundException, URISyntaxException
    {
        List<String> path = new ArrayList<>();
        for (String name : List.of("dev.javai18n.core.Localizable", "tools.jackson.databind.ObjectMapper",
                "tools.jackson.core.JsonParser", "com.fasterxml.jackson.annotation.JsonProperty"))
        {
            path.add(location(Class.forName(name)));
        }
        return path;
    }

    private static String location(Class<?> clazz) throws URISyntaxException
    {
        return Path.of(clazz.getProtectionDomain().getCodeSource().getLocation().toURI()).toString();
    }

    private List<String> runApp(List<String> classPath, String mode, List<String> loaderPath)
            throws IOException, InterruptedException
    {
        List<String> command = new ArrayList<>();
        command.add(Path.of(System.getProperty("java.home"), "bin", "java").toString());
        command.add("-cp");
        command.add(String.join(System.getProperty("path.separator"), classPath));
        command.add(ChildLoaderApp.class.getName());
        command.add(mode);
        command.addAll(loaderPath);

        Process process = new ProcessBuilder(command)
                .redirectError(ProcessBuilder.Redirect.DISCARD)
                .start();
        List<String> lines = new ArrayList<>();
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8)))
        {
            String line;
            while (null != (line = reader.readLine()))
            {
                lines.add(line);
            }
        }
        assertTrue(process.waitFor(60, TimeUnit.SECONDS), "ChildLoaderApp did not finish");
        assertEquals(0, process.exitValue(), "ChildLoaderApp failed: " + lines);
        return lines;
    }
}
