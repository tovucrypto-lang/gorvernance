# BQT production R8 rules.
# The app parses JSON manually with org.json (no reflection-based serializers),
# so the default optimize rules are sufficient. Keep line numbers for crash reports.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
