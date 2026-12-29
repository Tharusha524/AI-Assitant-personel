# LifePilot release shrinking rules.
# Room, Hilt, Navigation and kotlinx.serialization ship their own consumer rules.
# Add app-specific rules here only when a release build proves they are needed.

# PdfBox can use this decoder for JPEG 2000 pictures. LifePilot only reads a PDF's text, so it is left out.
-dontwarn com.gemalto.jp2.**

# Screens take these as arguments, and Navigation finds them by their full name.
-keep enum com.lifepilot.domain.** { *; }
