pluginManagement {
    includeBuild("build-logic")
}

rootProject.name = "oolang-jvm"

include(":oolang-ast")
include(":oolang-base")
include(":oolang-bytecode-generator")
include(":oolang-compiler")
include(":oolang-gradle-plugin")
include(":oolang-parser")
include(":oolang-semantic-analyzer")

project(":oolang-ast").projectDir = file("ast")
project(":oolang-base").projectDir = file("base")
project(":oolang-bytecode-generator").projectDir = file("bytecode-generator")
project(":oolang-compiler").projectDir = file("compiler")
project(":oolang-gradle-plugin").projectDir = file("gradle-plugin")
project(":oolang-parser").projectDir = file("parser")
project(":oolang-semantic-analyzer").projectDir = file("semantic-analyzer")
