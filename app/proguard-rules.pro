# Kotlin checks at run time that nothing it is given from Java is null, which only the system could do.
-processkotlinnullchecks remove

# Its native half isn't packaged (build.gradle.kts). Should anything start to use it, the build fails here instead of the app on
# phones before Android 14.
-checkdiscard class androidx.graphics.path.PathIterator
