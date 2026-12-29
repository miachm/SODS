# Frequently Asked Questions

## Does it work on Android?

Android is not an officially supported platform.
No version of it up to Android 17 (API 37) includes `javax.xml.stream`,
so you must add the API and an implementation of it.

[Woodstox] is a maintained choice:

```groovy
implementation 'stax:stax-api:1.0.1'
implementation 'com.fasterxml.woodstox:woodstox-core:7.3.0'
```

If you get a `ClassCastException` because another library
registered its own StAX provider, tell SODS which one to use
before loading or saving:

```java
SpreadSheet.setXmlInputFactory(com.ctc.wstx.stax.WstxInputFactory::new);
SpreadSheet.setXmlOutputFactory(com.ctc.wstx.stax.WstxOutputFactory::new);
```

[aalto-xml] is another one:

```groovy
implementation 'stax:stax-api:1.0.1'
implementation 'com.fasterxml:aalto-xml:1.3.3'
```

```java
SpreadSheet.setXmlInputFactory(com.fasterxml.aalto.stax.InputFactoryImpl::new);
SpreadSheet.setXmlOutputFactory(com.fasterxml.aalto.stax.OutputFactoryImpl::new);
```

Neither of them works next to [poi-on-android].
There, use the old reference implementation, `stax:stax:1.2.0`,
with `com.bea.xml.stream.MXParserFactory` and
`com.bea.xml.stream.XMLOutputFactoryBase`.

[Woodstox]: https://github.com/FasterXML/woodstox/
[aalto-xml]: https://github.com/FasterXML/aalto-xml/
[poi-on-android]: https://github.com/centic9/poi-on-android/
