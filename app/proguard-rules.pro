# Add project specific ProGuard rules here.
# You can control the set of applied configuration files using the
# proguardFiles setting in build.gradle.kts.
#
# For more details, see
#   https://developer.android.com/guide/developing/tools/proguard.html

# Keep line number information for readable crash stack traces when shrinking is enabled.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Room ships consumer rules for its generated implementation. Add any app-specific
# keep rules below when release minification is enabled.
