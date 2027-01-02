import com.into.websoso.setNamespace

plugins {
    id("websoso.android.library")
    id("websoso.android.compose")
}

android {
    setNamespace("core.common")

    defaultConfig {
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
}

dependencies {
    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.test.junit)
    androidTestImplementation(libs.espresso.core)
}
