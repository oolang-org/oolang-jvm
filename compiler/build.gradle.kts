plugins {
    id("oolang-commons")
}

dependencies {
    implementation(project(":oolang-bytecode-generator"))
    implementation(project(":oolang-parser"))
    implementation(project(":oolang-semantic-analyzer"))
}
