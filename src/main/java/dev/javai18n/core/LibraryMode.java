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
package dev.javai18n.core;

/**
 * Whether this library is on the module path or the class path. The answer depends only on how the library's
 * own jar was loaded, so it is fixed for the life of the JVM, and every class in the library shares it.
 */
final class LibraryMode
{
    /**
     * True when this library is in a named module, that is, on the module path. False when it is on the class
     * path, in the unnamed module of the class loader that loaded it.
     */
    static final boolean MODULE_PATH = LibraryMode.class.getModule().isNamed();

    private LibraryMode()
    {
    }
}
