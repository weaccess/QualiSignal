package com.ale.infra.xmpp.ksp;
public interface XmppChildConverter<T> { T convert(String name, java.util.Map<String,String> attrs, String text); }
