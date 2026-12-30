# Crash reports carry an exception's class name in place of its message, and Crashlytics does not
# translate messages back through the mapping file.
-keepnames class * extends java.lang.Throwable
