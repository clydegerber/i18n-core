# Changelog

All notable changes to this project will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/).

## [2.0.0] - 2027-01-01

### Added

- `LocalizationSettings`, with two JVM-wide settings for servers and other
  applications whose users' locales differ from the JVM's default locale. Both
  default to the JVM's default locale, so existing applications are unaffected.
  - The initial locale source supplies the locale each new `Localizable` starts
    with, for example from the current request. `LocalizableLogger` ignores it
    and starts with the JVM's default locale, so the language of the log does not
    depend on the request that created a logger.
  - The fallback locale source supplies the locale that bundles fall back to when
    none exists for the requested locale, in place of the JVM's default locale.
    `Locale.ROOT` goes straight to the base bundles. It works on the class path
    and the module path.
- Public constructors `LocalizableImpl(Locale)` and
  `LocalizationDelegate(Localizable, Locale)`, which create an object with a
  given initial locale instead of the one from the initial locale source, for
  example a request's locale passed to work done on another thread.
- `LocalizationDelegate` is serializable, so that an object that embeds one can
  be serialized, as when a web framework replicates a session. The object and
  its `LocaleEventListener`s must be serializable too; a listener that is not
  makes serialization fail rather than being dropped. The bundle is not
  serialized and is loaded again when first needed.
- `NamespaceBundleLoader`, the base for extending the library to server
  frameworks, which loads the bundles that share a base name, such as
  `com.example.messages`, the way a `Localizable` loads its own: in any of
  the library's formats, from any class loader, and falling back as
  `LocalizationSettings` says. A plain `ResourceBundle.getBundle` call finds
  JSON and XML bundles only on the class path, and only when the library is on
  the application class path. This class also works in a Spring Boot
  executable jar, a web application or an application server, and on the
  module path, through the provider interface for the base name. An adapter
  with settings of its own can give a loader its own control, for another
  suffix or a time to live on the class path, and its own fallback locale.
- An `AssociativeResourceBundleProvider(String suffix, String bundlePackage)`
  constructor, for a language pack: a module that adds translations for the
  bundles of another module. The provider reads bundles from the given package
  of its own module, by the simple name of the base name, because two modules
  in one layer can't contain the same package.

### Changed

- **Breaking:** on the module path, the library now loads bundles by calling
  `ResourceBundle.getBundle(baseName, locale, module)` on behalf of the module
  that contains them, so a module no longer registers a callback for it. A
  module still provides its bundles through a provider interface for each
  `Localizable` class or base name, declared with `uses` and `provides`, as the
  JDK's `ResourceBundleProvider` documentation describes, and now also exports
  the package of those interfaces to `dev.javai18n.core`, which the JDK requires
  for a call on the module's behalf. The library logs a warning that names the
  module when the `exports` or a `uses` declaration is missing. The JDK caches
  the bundles, and `ResourceBundle.clearCache(ClassLoader)` with the module's
  class loader removes them. Several modules can provide one interface, so
  translations can ship in a module of their own, with the new provider
  constructor.

### Removed

- `GetResourceBundleCallback`, `GetResourceBundleRegistrar`,
  `ModuleResourceBundleCallback` and `NoCallbackRegisteredForModuleException`,
  which the library's calls on a module's behalf replace. To migrate a module,
  remove its callback and the code that registers it, and add
  `exports <package>.spi to dev.javai18n.core` for each package of provider
  interfaces. Its interfaces, providers and `uses` and `provides`
  declarations stay as they are.

### Fixed

- When the library is on the module path and an application on the class path,
  the application's `Localizable` classes now find their bundles, in all of the
  library's formats. The lookup looked for a callback registered for the
  class's module and threw a `NoCallbackRegisteredForModuleException` for
  module `null`. The library now loads the bundles from the class's class
  loader, as on the class path, and so does `NamespaceBundleLoader` when no
  named module defines the base name's provider interface.
- `AssociativeResourceBundleControl` now reloads a changed bundle that is named
  with a suffix, such as `InvoiceBundle.json`, when a subclass gives cached
  bundles a time to live. It inherited the JDK's `needsReload`, which checks for
  the file under the base name without the suffix, so it never saw such a change.
  It now checks the names in the order it reads them. Applications that keep the
  default, caching bundles without expiring, are not affected.
- A subclass of `AssociativeResourceBundleProvider`, such as the one a module
  declares with `provides`, now reads bundles from its own module, as the JDK's
  `AbstractResourceBundleProvider` does. It read them from the module that called
  `ResourceBundle.getBundle`, so on the module path it found nothing when a
  framework made the call, for example Spring's `ResourceBundleMessageSource`.
  An instance of `AssociativeResourceBundleProvider` itself still reads from the
  calling module.
- On the module path, `AssociativeResourceBundleProvider` now finds the same
  bundles as `AssociativeResourceBundleControl` does on the class path. It tried
  only its own suffix. It now also tries the default suffix, `Bundle`, and the
  base name without a suffix, in the same order as the control.
- The library now works in a GraalVM native image without extra configuration.
  The jar carries native-image metadata that:
  - includes the library's DTDs and its own logger messages as resources.
    Without them, an application failed at its first lookup, unable to find
    the logger's bundle, and when an application included the logger's
    bundle itself, every XML bundle failed to parse and the lookup silently
    fell back to a parent locale's bundle;
  - initializes the class-path `ResourceBundle.Control` at build time. The
    JDK keeps `ResourceBundleControlProvider`s in a static field, which a
    native image initializes at build time, so without this, the image
    failed to build unless a framework initialized every class at build time.
    In a native image, the `dev.javai18n.core.bundleSuffix` property must
    therefore be set when the image is built.

## [1.5.1] - 2026-12-26

### Fixed

- On the class path, a `Localizable` now finds its bundles when the library is
  loaded by a class loader other than the application class loader, as in a
  Spring Boot executable jar, a web application's `WEB-INF/lib`, or an
  application server that shares one copy of the library among applications.
  Before, no bundle that relies on the `Bundle` suffix was found, including the
  library's own logger messages, so the first use failed with an
  `ExceptionInInitializerError`. The JDK looks for a
  `ResourceBundleControlProvider` only on the application class path, so the
  library now passes its control to `ResourceBundle.getBundle` directly, with
  each class's own class loader. On the class path, `GetResourceBundleCallback`s
  are no longer used.

### Changed

- The project URL in the POM, which Maven Central shows, now points to the
  documentation site, https://javai18n.dev/libraries/core/. The README links to
  it too.
- `LICENSE` now contains the official Apache License 2.0 text. The license
  itself is unchanged.
- Upgraded the Maven source plugin from 3.4.0 to 3.5.0. Build-time only, with no
  effect on consumers of this library.

## [1.5.0] - 2026-12-22

### Added

- A configurable bundle-name suffix, the string appended to a class name to form
  its bundle name. The default is still `Bundle`.
  - On the module path, a module chooses its suffix by calling the new
    `AssociativeResourceBundleProvider(String suffix)` constructor from its
    `ModuleProviderImpl`'s no-argument constructor.
  - On the class path, the `dev.javai18n.core.bundleSuffix` system property sets
    the suffix for the whole application. It is read once, before the first bundle
    is loaded. Bundles that use `Bundle`, including those of other libraries, are
    still found after any that use the configured suffix.
  - `AssociativeResourceBundleControl(String suffix)` builds a control that tries
    the given suffix, then `Bundle`, then the bare base name.

### Changed

- The project URLs and links point to the renamed repository,
  `clydegerber/i18n-core`.
- The `LocalizationDelegate` Javadoc now describes bundle names and the full lookup
  order, including the fallback to the JVM's default locale. It no longer says
  that class-path applications must register a `GetResourceBundleCallback`; only
  modules on the module path need one. The package has an overview page.

### Fixed

- Loading an XML bundle that declares the `java.util.Properties` DTD
  (`http://java.sun.com/dtd/properties.dtd`, as written by `Properties.storeToXML`)
  no longer fetches that DTD over the network. Previously the library downloaded it
  from java.sun.com, following redirects to oracle.com, with a 5-second timeout, and
  cached it only when the download succeeded, so an offline or firewalled
  application waited on every such load. Such documents were also validated against
  the strict DTD when online but against the library's more permissive DTD when
  offline. They are now always validated against a copy of the `java.util.Properties`
  declarations bundled in the jar, which allows only string entries; use the
  library's own public identifier for typed objects and arrays.

## [1.4.7] - 2026-12-19

### Changed

- Upgraded `tools.jackson.core:jackson-databind` from 3.3.0 to 3.3.1. No advisory
  is associated with this upgrade; as with previous releases, the newer version
  propagates to downstream consumers.
- Upgraded the Maven Surefire plugin from 3.6.1 to 3.7.0. Build-time only, with no
  effect on consumers of this library.

## [1.4.6] - 2026-11-13

### Changed

- Upgraded `tools.jackson.core:jackson-databind` from 3.2.4 to 3.3.0. No advisory
  is associated with this upgrade; as with previous releases, the newer version
  propagates to downstream consumers.
- The classpath-mode Surefire configuration now applies regardless of which Maven
  profiles are active, instead of living in an `activeByDefault` profile that Maven
  deactivated whenever another profile (such as `release`) was selected. Build-time
  only, with no effect on consumers of this library.

## [1.4.5] - 2026-10-30

### Changed

- Upgraded `tools.jackson.core:jackson-databind` from 3.2.3 to 3.2.4. No advisory
  is associated with this upgrade; as with previous releases, the newer version
  propagates to downstream consumers.
- Upgraded the Maven Surefire plugin from 3.6.0 to 3.6.1 and the Central publishing
  plugin from 0.11.0 to 0.12.0. Build-time only, with no effect on consumers of this
  library.

## [1.4.4] - 2026-09-25

### Changed

- Upgraded `tools.jackson.core:jackson-databind` from 3.2.2 to 3.2.3. No advisory
  is associated with this upgrade; as with previous releases, the newer version
  propagates to downstream consumers.
- Upgraded the Maven compiler plugin from 3.15.0 to 3.16.0 and the Maven Surefire
  plugin from 3.5.6 to 3.6.0. Build-time only, with no effect on consumers of this
  library.

## [1.4.3] - 2026-08-21

### Changed

- Upgraded `tools.jackson.core:jackson-databind` from 3.2.1 to 3.2.2. No advisory
  is associated with this upgrade; as with previous releases, the newer version
  propagates to downstream consumers.
- Upgraded JUnit from 6.1.1 to 6.1.3 (`junit-jupiter-engine`,
  `junit-platform-console`, `junit-platform-launcher`). Test scope only, with no
  effect on consumers of this library.

## [1.4.2] - 2026-07-16

### Security

- Upgraded `tools.jackson.core:jackson-databind` from 3.2.0 to 3.2.1 to resolve
  CVE-2026-59889 (`@JsonView` bypassed for `@JsonUnwrapped` Field/Setter properties)
  and GHSA-mhm7-754m-9p8w (`@JsonView` bypass for `EXTERNAL_PROPERTY` external-type-id
  properties). Neither advisory reaches this library's own Jackson usage, but the
  patched version propagates to downstream consumers.

## [1.4.1] - 2026-06-30

### Security

- Upgraded `tools.jackson.core:jackson-databind` from 3.1.0 to 3.2.0 to resolve
  multiple advisories, including GHSA-rmj7-2vxq-3g9f (`BasicPolymorphicTypeValidator`
  array allowlist bypass, HIGH) and GHSA-j3rv-43j4-c7qm (`PolymorphicTypeValidator`
  bypass via generic type parameters, HIGH); additional medium-severity advisories
  cover `@JsonView` bypasses, case-insensitive `@JsonIgnoreProperties` bypass,
  `InetSocketAddress` eager DNS resolution (SSRF), and deserialization of renamed
  `@JsonIgnore`d setters via private fields

### Changed

- Upgraded JUnit (`junit-jupiter-engine`, `junit-platform-console`,
  `junit-platform-launcher`) from 6.0.3 to 6.1.1
- Release artifact: `README.html` is now copied into the `apidocs` output directory
  alongside the generated Javadoc

### Fixed

- `ModuleProviderImpl`: added a Javadoc comment on the default constructor so the
  release profile's `doclint:all` Javadoc check produces zero warnings

## [1.4.0] - 2026-03-10

### Added

- `LocalizableLoggerBundle_es.properties`: Spanish locale for the framework's own log messages
- `Resource.getKey()`: public accessor for the bundle key (previously only accessible as a
  `protected` field to subclasses)
- `AttributeCollection`: Javadoc note explaining that implementing class packages must be
  registered via `AttributeCollectionResourceBundle.registerAttributeCollectionPackage()`
  before loading any bundle that references them

### Changed

- `I18NModuleRegistrar.ensureRegistered()`: replaced double-checked locking with
  `AtomicBoolean.compareAndSet` for correct thread-safe one-time initialization
- `GetResourceBundleRegistrar`: renamed public static `getGetResourceBundleCallback(Module)`
  to `getCallbackForModule(Module)`; made internal fields and methods `private`
- `NestedResourceBundle.handleGetObject()`: returns `null` instead of throwing
  `MissingResourceException` when a key is not found, honoring the `ResourceBundle` contract;
  uses `superBundle.handleGetObject(key)` instead of `superBundle.getObject(key)` to avoid
  exception-as-control-flow; key set cached with a `volatile` field
- `LocalizableLogger.getAvailableLocales()`: returns `AVAILABLE_LOCALES.clone()` instead of
  the backing array directly
- `LocalizableLogger.createLocalizableLogger()`: documented that the returned logger uses the
  i18n framework's own `LocalizableLoggerBundle`; consumers needing a logger backed by their
  own message catalogue should subclass `LocalizableLogger` from within their own module
- `LocalizableImpl`: removed redundant `throws NoCallbackRegisteredForModuleException`
  declarations from `setBundleLocale()` and `getResourceBundle()`
- `Resource`: made `source` and `key` fields `private final`; constructor now null-checks
  both parameters
- `ResourcefulDelegate`: constructor now null-checks both `resource` and `eventHandler`
- `AssociativeResourceBundleControl`, `AssociativeResourceBundleProvider`: made `locator`
  fields `private final`
- `AssociativeResourceBundleLocator`: corrected constructor Javadoc — empty suffix is valid
  (used internally by `noSuffixLocator`)
- `AttributeCollectionResourceBundle`: changed `props` type from `ConcurrentHashMap` to
  `Map`; added `handleKeySet()` override so `ResourceBundle`'s built-in `keySet()` caching
  works correctly; `getKeys()` now delegates to `keySet()`
- `LocalizableLoggerBundle.properties` (all locales): removed unnecessary literal `"`
  characters surrounding log message values

### Fixed

- `JsonResourceBundle`, `XMLResourceBundle`: null top-level values now throw `IOException`
  instead of being silently dropped — a null value at the top level of a bundle is invalid
  input; null values within `AttributeCollection` attributes continue to be supported
- `AttributeCollectionResourceBundle.resolveConstructor()`: error messages for "does not
  implement AttributeCollection" and "public no-arg constructor not found" now include the
  class name

## [1.3.3] - 2026-03-06

### Added

- `exports dev.javai18n.core.spi` in `module-info.java` so that `LocalizableLoggerProvider`
  is visible to downstream modules and appears in the published Javadoc, consistent with
  how `dev.javai18n.swing` exports its `spi` package

## [1.3.2] - 2026-03-06

### Removed

- Vestigial `META-INF/services/` entries for `XxxProvider` interfaces (1 main, 10 test):
  these files were not consulted in either classpath mode (which uses
  `AssociativeResourceBundleControl` installed via `java.util.spi.ResourceBundleControlProvider`)
  or module-path mode (which uses `module-info.class` `provides` directives)
- Step from `README.md` documenting creation of `META-INF/services/` `XxxProvider` files

## [1.3.1]

### Security

- Upgraded `tools.jackson.core:jackson-databind` from 3.0.4 to 3.1.0 to resolve
  GHSA-72hv-8253-57qq (Number Length Constraint Bypass in Async Parser, HIGH severity),
  which affects `jackson-core` 3.0.0–3.0.x via transitive dependency

## [1.3]

### Added

- `I18NModuleRegistrar`: new class that consolidates `GetResourceBundleCallback` registration
  and `dev.javai18n.core` `AttributeCollection` package registration into a single idempotent
  `ensureRegistered()` call, replacing per-class registration boilerplate

### Changed

- **Breaking**: `XMLResourceBundle` XML documents must now declare the local DTD using the
  PUBLIC identifier `-//dev.javai18n//DTD Properties//EN` instead of a relative or absolute
  system ID. The required form is:
  `<!DOCTYPE properties PUBLIC "-//dev.javai18n//DTD Properties//EN" "dev/javai18n/core/properties.dtd">`.
  Documents referencing the Sun/Oracle system ID (`http://java.sun.com/dtd/properties.dtd`
  or the `https` variant) continue to work unchanged.
- `XMLResourceBundle.PropertiesDtdResolver`: replaced heuristic system-ID path matching
  (`startsWith("file:")`, `endsWith("properties.dtd")`) with an exact match on the PUBLIC
  identifier; removed `isLocalPropertiesDtd()` and `LOCAL_DTD_NAME`; added `LOCAL_DTD_PUBLIC_ID`
- `LocalizableImpl` and `LocalizableLogger` static initializers now call
  `I18NModuleRegistrar.ensureRegistered()` instead of registering directly with
  `GetResourceBundleRegistrar`
- Expanded class-level Javadoc for `JsonResourceBundle` and `XMLResourceBundle` with
  string-only and typed-object bundle examples; documented `AttributeCollection` usage,
  the `type` field/attribute, no-arg constructor requirement, and package registration
- `README.md` XML sample updated to use the PUBLIC identifier DOCTYPE declaration

## [1.2.1]

### Changed

- `GetResourceBundleRegistrar.registerCallbackForModule()`: replaced `synchronized(map)`
  with `ConcurrentHashMap.putIfAbsent()` to avoid defeating the lock-free design
- `LocalizationDelegate`: replaced `synchronized(lock)` with `ReentrantReadWriteLock`
  so read-heavy methods (`getBundleLocale()`, `getResourceBundle()`) no longer contend
  with writes
- `LocalizableLogger.getAvailableLocales()`: made the locale array `static final` and
  removed the defensive `clone()`, eliminating an allocation on every call
- `NestedResourceBundle`: replaced `Enumeration`-based iteration in `getKeys()` and
  `handleKeySet()` with bulk `keySet()` / `addAll()` operations; added `keySet()`
  override to include superBundle keys
- `AttributeCollectionResourceBundle.getKeys()`: replaced `Enumeration`-based iteration
  with `props.keySet()` / `parent.keySet()` and bulk `addAll()`
- `AttributeCollectionResourceBundle.constructAttributeCollectionObject()`: cached
  validated `Constructor` instances in a `ConcurrentHashMap` to avoid repeated
  reflection; extracted `resolveConstructor()` method
- `XMLResourceBundle.PropertiesDtdResolver`: refactored to follow HTTP redirects across
  hosts/protocols when fetching the Sun properties DTD; falls back to local DTD on
  network failure instead of throwing
- `JsonResourceBundle`: improved error messages for invalid JSON structure (non-object
  root, missing type field)

### Fixed

- `XMLResourceBundle.PropertiesDtdResolver`: unrecognized DTD system IDs are now blocked
  to prevent XXE attacks (previously only null system IDs were blocked)
- `README.md`: fixed typo in API Reference table (`AssociateResourceBundleLocator` →
  `AssociativeResourceBundleLocator`)

## [1.2]

### Changed

- Rewrote `JsonResourceBundle` to use Jackson's tree model (`ObjectMapper.readTree()`)
  instead of the streaming token parser, reducing ~260 lines to ~60
- Rewrote `XMLResourceBundle` to use the standard DOM API (`DocumentBuilder`)
  instead of Jackson XML's streaming parser, eliminating the `jackson-dataformat-xml`
  dependency entirely
- `XMLResourceBundle` constructor now throws only `IOException` (previously also
  threw `XMLStreamException`); XML parse errors are wrapped in `IOException`
- Adapted `PropertiesDtdResolver` from `XMLResolver` to `EntityResolver` for use
  with the DOM API
- Restored Java 17 as the minimum compiler target (removed use of
  `StackWalker.Option.DROP_METHOD_INFO` which required Java 22, and
  `Locale.of()` which required Java 19)

### Removed

- `jackson-dataformat-xml` dependency — XML bundles now use the standard
  `javax.xml.parsers` DOM API included in `java.xml`
- `jackson-core` explicit dependency (transitive via `jackson-databind`)
- `XMLStreamException` from the public API of `XMLResourceBundle`,
  `AssociativeResourceBundleLocator`, and `AssociativeResourceBundleControl`

## [1.1]

### Added

- `ResourcefulDelegate` delegation helper for `Resourceful` behavior

### Changed

- `LocalizableLogger` constructor visibility from `private` to `protected` to
  allow subclassing from other modules
- Upgraded Jackson from 2.21.0 (`com.fasterxml.jackson`) to 3.0.4 (`tools.jackson`)
- Upgraded JUnit from 5.13.4 / 1.13.4 to 6.0.3
- Upgraded maven-surefire-plugin from 3.5.4 to 3.5.5
- Minimum Java version is now 17 (required by Jackson 3 and JUnit 6)

## [1.0.0]

### Added

- `Localizable` and `Resourceful` interfaces for marking locale-sensitive
  classes and resource-dependent objects
- `LocalizableImpl` base class implementing `Localizable`
- `LocalizationDelegate` for polymorphic resource bundle resolution that
  mirrors class inheritance
- `Resource` for encapsulating a `Localizable` source and string key for lookup
- `JsonResourceBundle` for loading typed resources from JSON files
- `XMLResourceBundle` for loading typed resources from XML files
- `NestedResourceBundle` for composing resource bundles with parent fallback
- `AttributeCollection` interface for typed objects in JSON/XML bundles
- `AttributeCollectionResourceBundle` for serving `AttributeCollection`
  objects from resource bundles
- `LocalizableLogger` for logging with localized messages
- `AssociativeResourceBundleLocator` for multi-format bundle location
- `AssociativeResourceBundleControl` and `AssociativeResourceBundleControlProvider`
  for classpath resource bundle loading
- `AssociativeResourceBundleProvider` for module-path resource bundle loading
- `GetResourceBundleCallback` and `GetResourceBundleRegistrar` for
  cross-module bundle loading
- `ModuleResourceBundleCallback` default `GetResourceBundleCallback` implementation
- `ResourceStreamLoader` helper for loading resources via Modules or ClassLoaders
- `NoCallbackRegisteredForModuleException` for missing module callback errors
- Classpath and module-path test profiles
- Release profile with javadoc and source jar generation
