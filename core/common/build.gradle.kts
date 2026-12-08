import com.into.websoso.setNamespace

plugins {
    id("websoso.android.library")
    id("websoso.android.compose")
}

android {
    setNamespace("core.common")
}

dependencies {
    testImplementation(libs.junit)
}
