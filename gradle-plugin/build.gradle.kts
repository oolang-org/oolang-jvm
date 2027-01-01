plugins {
    id("oolang-commons")
    `java-gradle-plugin`
}

dependencies {
    implementation(project(":oolang-compiler"))

    testImplementation(gradleTestKit())
}

gradlePlugin {
    plugins {
        create("oolang") {
            id = "oolang"
            implementationClass = "org.oolang.gradle.plugin.OolangGradlePlugin"
        }
    }
}
