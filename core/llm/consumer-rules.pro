# Native code calls these by name.
-keep class com.lifepilot.core.llm.LlamaNative { native <methods>; }
-keep class com.lifepilot.core.llm.TokenSink { *; }
-keep class * implements com.lifepilot.core.llm.TokenSink { boolean onToken(java.lang.String); }
