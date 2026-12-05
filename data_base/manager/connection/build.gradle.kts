plugins {
    kotlin("jvm")
    id("java-library")
}

group = "gog.my_project.data_base.manager.connection"
version = "unspecified"

repositories {
    mavenCentral()
}

dependencies {
    api(project(":data_base:core"))
    api(project(":data_base:operation:config"))

    testImplementation(kotlin("test"))

    implementation("mysql:mysql-connector-java:8.0.33")
    implementation("org.xerial:sqlite-jdbc:3.41.2.2")
}

tasks.test {
    useJUnitPlatform()
}
kotlin {
    jvmToolchain(24)
}
