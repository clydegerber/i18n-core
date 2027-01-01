# i18n-core

A Java internationalization framework that:

- Enables developers to designate Locale-sensitive objects via the Localizable
  and Resourceful interfaces
- Extends the standard `ResourceBundle` API with JSON and XML resource bundles
  to serve complex, typed objects without code or compilation
- Supports polymorphic resource inheritance to enable re-use of localized content
- Provides locale change events for dynamic Locale selection
- Supports ResourceBundle deployment in either classpath or module mode

Documentation, guides and the API reference are at [javai18n.dev](https://javai18n.dev/libraries/core/).

## Design Philosophy

### Get it right the first time

Too often, software is built for a local market first, then
reworked to support internationalization, then localized for
additional markets. That middle step is rework, and rework
often produces a lower quality result at higher cost than
getting it right the first time. An internationalization
framework should make it natural to build global software from
the start, so that internationalization is part of the design
rather than a retrofit.

### Capture the designer's intent

Designers need a vocabulary for expressing what is
locale-sensitive and what is not. The `Localizable` and
`Resourceful` interfaces provide that vocabulary. Marking a
class as `Localizable` declares that it has locale-dependent
behavior and can serve as a source of localized resources.
Marking an object as `Resourceful` declares that it depends on
an external source for its localized content. These distinctions
are visible in the design, not buried in implementation details.

### Leverage class context for correct translations

A single English word may require different translations
depending on context. The word "cancel" on a button that
dismisses a dialog has a different meaning than "cancel" on a
radio button that voids a financial instrument. Translators
need context to choose the right term, and the class hierarchy
provides that context naturally.

Polymorphic properties allow resource bundles to follow the same
inheritance rules as the classes they serve. A `ResourceBundle`
for class `Foo extends Bar` first searches `Foo`'s resources,
then falls back to `Bar`'s resources, mirroring method
resolution. This enables appropriate reuse: shared translations
are defined once in a base class, while subclasses override only
what their specific context requires.

### Maximize reuse without sacrificing quality

Reusing localized resources saves time and money, but reusing
them out of context results in poor translations. The
polymorphic property mechanism strikes the right balance.
Resources are inherited by default, so common translations are
never duplicated. But each class can override any resource to
provide a translation that fits its specific context. If two
classes send the same message, that may be an opportunity for
further abstraction in the design.

### Localize complex types, without code or compilation

`PropertyResourceBundle` supports only strings.
`ListResourceBundle` supports arbitrary objects but requires
Java code and a compilation step for every locale. JSON and XML
resource bundles eliminate this trade-off: they can represent
complex typed objects (images, structured settings, grouped
properties) while remaining editable by translators and
localizers without a development environment. Adding a new
locale or changing a tooltip is an edit to a resource file, not
a code change.

### Support dynamic locale selection

Applications, particularly multilingual web applications, may
need to change locale at runtime. The `Localizable` interface
includes a `LocaleEvent` mechanism so that when one object
changes its locale, all interested listeners can update
themselves automatically.

### Deploy ResourceBundles on the classpath as well as via JPMS

Deployment of ResourceBundles in modular applications requires
the use of the ResourceBundleProvider service API. This can
cause rework when changing the deployment model. The framework
supports use of ResourceBundles in either deployment model, so
long as the additional module declarations and service
configuration are provided for module deployment. On the module
path, that is the JDK's own convention: a provider interface for
each class or base name that has bundles, declared with `uses`
and `provides`, and `opens` for the packages that contain bundle
files.

## Requirements

- Java 17 or later
- Jackson Databind (provided as a transitive dependency)

## Installation

### Maven

```xml
<dependency>
    <groupId>dev.javai18n</groupId>
    <artifactId>i18n-core</artifactId>
    <version>2.0.0</version>
</dependency>
```

### Module Declaration

```java
module my.module
{
    requires dev.javai18n.core;
    exports my.module.pkg.spi to dev.javai18n.core;
    opens my.module.pkg to dev.javai18n.core;
    uses my.module.pkg.spi.MyClassProvider;
    provides my.module.pkg.spi.MyClassProvider with my.module.internal.Bundles;
}
```

On the module path, a module provides the bundles of each `Localizable` class
through the provider interface that the JDK derives from the class name, here
`my.module.pkg.spi.MyClassProvider` for `my.module.pkg.MyClass`, and opens the
packages that contain bundle files to the library; see
[Module System Integration](#on-the-module-path). On the class path, nothing
needs to be declared.

## Quick Start

### 1. Define a Localizable class

```java
public class MyComponent extends LocalizableImpl
{
    public String getGreeting()
    {
        return getResourceBundle().getString("greeting");
    }
}
```

### 2. Create a resource bundle

By convention, the library appends `Bundle` to the class name
when searching for resources. For `com.example.MyComponent`, it
searches for `com/example/MyComponentBundle` in these formats
(in order):

1. Java class
2. JSON (`.json`)
3. XML (`.xml`)
4. Properties (`.properties`)

**MyComponentBundle.properties:**
```properties
greeting=Hello!
```

**MyComponentBundle_fr.properties:**
```properties
greeting=Bonjour!
```

### 3. Use it

```java
MyComponent comp = new MyComponent();

comp.setBundleLocale(Locale.ENGLISH);
comp.getGreeting();  // "Hello!"

comp.setBundleLocale(Locale.FRENCH);
comp.getGreeting();  // "Bonjour!"
```

## Resource Bundle Formats

### Properties

Standard Java `.properties` files with string key-value pairs.

### JSON

JSON resource bundles support strings, numbers, booleans,
arrays, and custom typed objects:

```json
{
    "greeting": "Hello!",
    "count": 42,
    "colors": ["red", "green", "blue"],
    "settings":
    {
        "type": "com.example.AppSettings",
        "theme": "dark",
        "fontSize": 14
    }
}
```

### XML

XML resource bundles use a superset of the standard Java
properties DTD:

```xml
<?xml version="1.0" encoding="UTF-8"?>
<!DOCTYPE properties PUBLIC "-//dev.javai18n//DTD Properties//EN" "dev/javai18n/core/properties.dtd">
<properties>
    <entry key="greeting">Hello!</entry>
    <entry key="colors">
        <array>
            <item>red</item>
            <item>green</item>
            <item>blue</item>
        </array>
    </entry>
    <entry key="settings">
        <object type="com.example.AppSettings">
            <entry key="theme">dark</entry>
            <entry key="fontSize">14</entry>
        </object>
    </entry>
</properties>
```

### Custom Objects via AttributeCollection

To use typed objects in JSON or XML bundles, implement the
`AttributeCollection` interface and register the package:

```java
public class AppSettings
        implements AttributeCollection
{

    private String theme;
    private int fontSize;

    // public no-arg constructor required
    public AppSettings() {}

    @Override
    public void setAttribute(
            String name, Object value)
    {
        switch (name)
        {
            case "theme" ->
                this.theme = (String) value;
            case "fontSize" ->
                this.fontSize = (Integer) value;
        }
    }

    public String getTheme() { return theme; }
    public int getFontSize() { return fontSize; }
}

// Register before loading any resource bundles
// that reference this package
AttributeCollectionResourceBundle.registerAttributeCollectionPackage("com.example");
```

## Core Concepts

### Localizable and Resourceful

The `Localizable` interface provides `getBundleLocale()`,
`setBundleLocale()`, `getResourceBundle()`, and fires
`LocaleEvent`s when the object's locale changes. Use `LocalizableImpl`
or `LocalizationDelegate` as base implementations.

The `Resourceful` interface marks objects that receive their
localized resources from an external `Resource`. A `Resource`
encapsulates a `Localizable` source and a string key, providing
`getString()`, `getObject()`, and `getStringArray()` accessors.
This is useful for reusable components like buttons and labels
that appear in many contexts and cannot provide their own
localized resources.

Some objects may be both Localizable and Resourceful. For
example, a menu that manages its own locale but also needs
external resources for its label.

### NestedResourceBundle

A `NestedResourceBundle` wraps a standard `ResourceBundle`
(the *delegate*) and links to an optional *superBundle*
representing the next level up in a nesting hierarchy. When
a key is looked up:

1. The delegate is searched first.
2. If not found, the locale fallback parent chain is walked,
   searching each parent's delegate.
3. If still not found, the lookup continues into the
   superBundle, repeating from step 1 at the next level.

This is a general-purpose nesting mechanism. It does not
dictate what the hierarchy represents; it simply provides
a multi-level fallback search across linked ResourceBundles.

### Polymorphic Resource Inheritance

`LocalizationDelegate` uses `NestedResourceBundle` to build
a resource hierarchy that mirrors the class hierarchy. When
`getNestedResourceBundle()` is called, it walks from the
concrete class up through each superclass that implements
`Localizable`, loads a `ResourceBundle` for each class (on
the module path, through the provider of the class's module),
and links them
together as nested levels. The most derived class is at the
top; the base class is at the bottom.

For class `Foo extends Bar`, the resulting structure looks
like this:

```
FooBundle_fr_CA  ->  FooBundle_fr  ->  FooBundle
       |                                   |
BarBundle_fr_CA  ->  BarBundle_fr  ->  BarBundle
```

Horizontal arrows represent locale fallback (the standard
`ResourceBundle` parent chain). Vertical arrows represent
the superBundle link between nesting levels. A key lookup
starts at `FooBundle_fr_CA`, walks across to `FooBundle`,
then drops down to `BarBundle_fr_CA` and walks across to
`BarBundle`.

This means subclasses inherit all parent resources by
default and can override any of them simply by defining the
same key in their own bundle.

### Locale Change Events

```java
public class MyListener implements LocaleEventListener
{
    public void processLocaleEvent(LocaleEvent event)
    {
        // Update UI, refresh data, etc.
    }
}

MyListener listener = new MyListener();

myLocalizable.addLocaleEventListener(listener);

// fires event and invokes MyListener.processLocaleEvent()
myLocalizable.setBundleLocale(Locale.JAPANESE);
```

### Module System Integration

This documentation says the library runs **on the module path** when it is a
named module: launched with `--module-path`, linked into a `jlink` image, or
loaded in a module layer, as an application server or launcher may do.
Otherwise it runs **on the class path**, including in a Spring Boot executable
jar, a web application and other deployments whose frameworks load it with
class loaders of their own.

It also distinguishes two ways of looking up a bundle:

- **Through the library**: a `Localizable` object's `getResourceBundle()`.
  The library finds the bundles, in any of its formats, and falls back as
  `LocalizationSettings` says.
- **With a plain call**: a call to `ResourceBundle.getBundle(baseName, locale)`
  that doesn't go through the library, whether your own code makes it or a
  framework or another library does, as Spring's `ResourceBundleMessageSource`
  and Hibernate Validator do. The JDK finds the bundles, the library takes part
  only where the JDK lets it, and a locale without a bundle falls back to the
  JVM's default locale.

#### On the class path

A `Localizable` passes the library's AssociativeResourceBundleControl to
`ResourceBundle.getBundle` itself, so its bundles load in JSON and XML as well
as Java class and properties formats, whichever class loader loads the
library. Nothing needs to be declared.

The AssociativeResourceBundleControlProvider class implements the
ResourceBundleControlProvider interface and is referenced in the
META-INF/services/java.util.spi.ResourceBundleControlProvider file, so that
plain calls, such as an application's existing calls or a framework's, can
also find JSON and XML bundles. The JDK looks for this provider only through
the system class loader, so this applies only when the library is on the
application class path: a plain `java -cp` launch, a flat (shaded) jar, or
Spring Boot's extracted layout. It doesn't apply in a Spring Boot executable
jar or a web application's `WEB-INF/lib`. There, plain calls find only Java
class and properties bundles.

#### On the module path

On the module path, bundles are found through the JDK's own convention, which
its [`ResourceBundleProvider`](https://docs.oracle.com/en/java/javase/17/docs/api/java.base/java/util/spi/ResourceBundleProvider.html)
documentation describes. For each `Localizable` class, the module that
contains the bundles defines a provider interface whose name the JDK derives
from the class name: for `org.example.MyClass`, the interface
`org.example.spi.MyClassProvider`. One
subclass of AssociativeResourceBundleProvider can implement all of a module's
interfaces:

```java
package org.example.spi;

public interface MyClassProvider extends java.util.spi.ResourceBundleProvider {}
```

```java
package org.example.internal;

import dev.javai18n.core.AssociativeResourceBundleProvider;
import org.example.spi.MyClassProvider;

/**
 * Loads this module's bundles in the i18n-core library's formats.
 */
public class Bundles extends AssociativeResourceBundleProvider implements MyClassProvider {}
```

The module declares each interface with `uses` and `provides`, exports the
`spi` package to the library, and opens the packages that contain bundle files
so that the provider can read them:

```java
module org.example
{
    requires dev.javai18n.core;
    exports org.example.spi to dev.javai18n.core;
    opens org.example to dev.javai18n.core;
    uses org.example.spi.MyClassProvider;
    provides org.example.spi.MyClassProvider with org.example.internal.Bundles;
}
```

The library loads a bundle by calling
`ResourceBundle.getBundle(baseName, locale, module)` on behalf of the module
that contains it. The JDK uses the module's providers for such a call only if
the module declares `uses` for the interface and exports its package to the
library, so the library logs a warning naming the module when either is
missing. The library declares its own `uses` for the interface at run time.

- A class without an interface has no bundle of its own, as a class on the
  class path has none without bundle files, and the lookup moves on to its
  superclass.
- A `Localizable` subclass in another module needs an interface and
  declarations in that module, because each class's bundles are loaded on
  behalf of its own module.
- A package that contains only bundle files, and no classes, works too: its
  interface goes in the `spi` package next to it. For such a package, `javac`
  warns that the package in an `opens` declaration is empty or does not exist,
  because it sees only source files; at run time, the module contains the
  package.
- The same declarations serve plain calls from the module itself. A plain call
  from another module, such as a framework's, also finds the bundles if that
  module declares `uses` for the interface, or is an automatic module, which
  may use any service. A library with its own `module-info.java` and no such
  declaration finds only Java class and properties bundles.

The JDK caches the bundles. `ResourceBundle.clearCache(ClassLoader)`, with the
module's class loader, removes them. `ResourceBundle.clearCache()` called by
the application doesn't, because the JDK keeps them under the library's
module, which made the call. A `Localizable` object keeps the bundle it has
until its locale changes.

Code on the class path while the library is on the module path declares
nothing: the library loads its bundles from its class loader with
AssociativeResourceBundleControl, as on the class path, and caches them for as
long as the class that they belong to.

#### Language packs

On the module path, translations can ship in a module of their own, because
several modules can provide one interface. The module whose bundles are
translated exports its `spi` package to every module, so that the pack can
implement its interfaces, rather than only to the library. Two modules in one
layer can't contain the same package, and a directory of bundle files is a
package, so the pack keeps its translations in a package of its own and gives
the provider's constructor that package:

```java
module org.example.fr
{
    requires dev.javai18n.core;
    requires org.example;
    opens org.example.fr to dev.javai18n.core;
    provides org.example.spi.MyClassProvider with org.example.fr.FrenchBundles;
}
```

```java
package org.example.fr;

import dev.javai18n.core.AssociativeResourceBundleProvider;
import org.example.spi.MyClassProvider;

public class FrenchBundles extends AssociativeResourceBundleProvider implements MyClassProvider
{
    public FrenchBundles()
    {
        super("Bundle", "org.example.fr");
    }
}
```

The French bundle for `org.example.MyClass` is then
`org/example/fr/MyClassBundle_fr.json` in the pack. The base bundle and the
other translations still come from `org.example`. When the application is
launched with `java -m`, the pack is added because `org.example` declares
`uses` for the interface; `jlink` adds it with `--add-modules` or
`--bind-services`.

The AssociativeResourceBundleProvider and AssociativeResourceBundleControl both make use of the
AssociativeResourceBundleLocator class to locate and load ResourceBundles.

### Loading bundles by base name

`NamespaceBundleLoader` is the base for extending this library to server
frameworks. A framework looks text up through an API of its own, such as a
message source, an i18n provider or a validation message interpolator, by a
base name and a key rather than by class. An adapter that implements that API
can load the bundles with `NamespaceBundleLoader`, which finds them the way a
`Localizable` finds its own: in any of the library's formats, in any class
loader, on the class path and on the module path, falling back as
`LocalizationSettings` says. Nothing else in the library uses it.

Once a framework's API is backed by an adapter, the lookups made through it,
such as the messages on a page and validation messages, can come from JSON and
XML bundles with no change to the code that makes them, and existing properties
files keep working beside the new formats. The application can also, if it
chooses, give its own classes bundles that follow the class hierarchy, by
making them `Localizable`: extending `LocalizableImpl`, or implementing
`Localizable` with a `LocalizationDelegate`. The two work side by side and
independently: a `Localizable` looks its bundles up by class name and walks the
class hierarchy, an adapter looks them up by base name with only the locale
fallback, and they're cached apart. Both fall back as `LocalizationSettings`
says, so they agree on the fallback locale.

A plain call for a base name such as `com.example.messages`, one that doesn't
go through an adapter, has limits that depend on how the application runs:

- **On the class path**, it finds JSON and XML bundles only when this library
  is on the application class path, where the JDK finds
  AssociativeResourceBundleControlProvider. In a Spring Boot executable jar, a
  web application, an application server, or a framework with class loaders of
  its own, such as Quarkus's packaged application, it finds only Java class and
  properties bundles.
- **On the module path**, it finds JSON and XML bundles through the provider
  interface for its base name, such as `com.example.spi.messagesProvider`,
  declared as under [Module System Integration](#on-the-module-path), when the
  calling module may use it. That needs a base name with a package.
- **In both**, a locale without a bundle falls back to the JVM's default locale.

An instance holds the class loader it last loaded from, so keep it no longer
than that class loader: in a static field of a class that the same class
loader loads, or in an object the application creates, such as a framework's
bean. Kept in a static field of a class that a shared or parent class loader
loads, it would keep a web application's class loader from being collected
after the application is undeployed or reloaded.

```java
public final class Messages
{
    private static final NamespaceBundleLoader MESSAGES = new NamespaceBundleLoader("com.example.messages");

    public static String get(String key, Locale locale)
    {
        return MESSAGES.getBundle(locale, Messages.class.getClassLoader()).getString(key);
    }
}
```

Without a class loader, `getBundle(locale)` uses the thread's context class
loader. On the class path, it keeps its bundles apart from those of plain calls
in the same class loader, because the JDK's cache distinguishes class loaders
but not controls. On the module path, it loads through the provider interface
for the base name, as described under
[Module System Integration](#on-the-module-path), even if the base name's
package contains only bundle files. If no named module defines that interface,
as when the bundles are on the class path, it loads them from the class loader,
as on the class path.

An adapter with settings of its own can give a loader its own control and
fallback locale:

```java
NamespaceBundleLoader messages = new NamespaceBundleLoader("com.example.messages",
        new AssociativeResourceBundleControl("Messages"), () -> Locale.ROOT);
```

On the class path, the control loads the bundles, so a subclass can give them
another suffix or a time to live. On the module path no control can be passed,
so the module's provider decides how they're read, and the JDK caches them.
The fallback locale source is read at each lookup, and works in both modes.

A library's own plain calls can't be changed. On the class path, they find
JSON and XML bundles if this library is put on the application class path. On
the module path, they do if the library is an automatic module, or declares
`uses` for the base name's provider interface.

## API Reference

| Class / Interface | Description |
|---|---|
| `Localizable` | Interface for locale-aware objects |
| `Localizable.LocaleEvent` | Event fired when a `Localizable` object changes its locale |
| `Localizable.LocaleEventListener` | Listener interface for `LocaleEvent`s |
| `LocalizableImpl` | Base class implementing `Localizable` |
| `LocalizableLogger` | A `System.Logger` that is `Localizable` |
| `LocalizationDelegate` | Delegation helper for bundles and polymorphic inheritance support |
| `NamespaceBundleLoader` | Base for adapters that extend the library to server frameworks; loads the bundles for a base name |
| `Resourceful` | Interface for objects with a `Resource` |
| `Resource` | Encapsulates source and key for lookup |
| `ResourcefulDelegate` | Delegation helper for Resourceful behavior |
| `NestedResourceBundle` | ResourceBundle hierarchy support |
| `JsonResourceBundle` | Bundle loaded from JSON |
| `XMLResourceBundle` | Bundle loaded from XML |
| `AttributeCollection` | Interface for typed objects from JSON/XML entries |
| `AttributeCollectionResourceBundle` | Base for JSON/XML bundles |
| `AssociativeResourceBundleLocator` | Multi-format bundle locator |
| `AssociativeResourceBundleControl` | `ResourceBundle.Control` using `AssociativeResourceBundleLocator` |
| `AssociativeResourceBundleControlProvider` | `ResourceBundleControlProvider` using `AssociativeResourceBundleControl` |
| `AssociativeResourceBundleProvider` | A `ResourceBundleProvider` for the module path, which a module's provider interfaces are implemented with |
| `ResourceStreamLoader` | Helper for loading resources via Modules or ClassLoaders |

## Building

```bash
mvn clean package
```

To build with sources JAR, javadoc JAR, and GPG signing for
release:

```bash
mvn -Prelease clean package
```

## Testing

To execute unit tests under JPMS:

```bash
mvn clean test -Ptest-modulepath
```

To execute unit test on the classpath:

```bash
mvn clean test
```

You will see some messages on std out that confirm whether the tests are running under JPMS or the classpath:

```bash
[INFO]      [exec] === MODULE DEBUG INFO ===
[INFO]      [exec] Module isNamed: true
[INFO]      [exec] Module name: dev.javai18n.core.test
[INFO]      [exec] Module descriptor: module ...
[INFO]      [exec] =========================
[INFO]      [exec] jdk.module.path:...
[INFO]      [exec] java.class.path:
[INFO]      [exec] =========================
[INFO]      [exec]  Running in MODULE mode
[INFO]      [exec]  Module name: dev.javai18n.core.test
```

## License

This project is licensed under the
[Apache License, Version 2.0](LICENSE).
