plugins {
    `java-test-fixtures`
    kotlin("jvm")
}

java {
    toolchain {
        languageVersion.set(JavaLanguageVersion.of(17))
    }
    withSourcesJar()
}

kotlin {
    compilerOptions {
        freeCompilerArgs.addAll("-Xjsr305=strict")
    }
}

val contractGenerator: Configuration by configurations.creating

dependencies {
    implementation("org.bouncycastle:bcprov-jdk18on:1.87")
    implementation("org.bouncycastle:bcpkix-jdk18on:1.87")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("com.fasterxml.jackson.module:jackson-module-kotlin:2.21.10")

    implementation("org.web3j:core:5.0.0") {
        exclude(group = "org.bouncycastle")
        exclude(group = "com.github.jnr")
        exclude(group = "org.java-websocket")
    }
    contractGenerator("org.web3j:codegen:5.0.0")

    testFixturesImplementation("org.bouncycastle:bcprov-jdk18on:1.87")
    testFixturesImplementation("org.bouncycastle:bcpkix-jdk18on:1.87")

    testImplementation("org.junit.jupiter:junit-jupiter-api:5.13.3")
    testRuntimeOnly("org.junit.jupiter:junit-jupiter-engine:5.13.3")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher:1.13.3")
}

tasks.withType<Test> {
    useJUnitPlatform()
    environment("POLYGON_RPC_URL", "http://localhost:18545")
    environment("IPFS_API_URL", "http://localhost:15001")
}

tasks.named<Jar>("jar") {
    enabled = true
}

tasks.register<JavaExec>("generateContractWrapper") {
    val contract = layout.projectDirectory.dir("src/main/resources/contract")
    classpath = contractGenerator
    mainClass.set("org.web3j.codegen.SolidityFunctionWrapperGenerator")
    args(
        "-a", contract.file("SceneRegistry.abi"),
        "-b", contract.file("SceneRegistry.bin"),
        "-o", layout.projectDirectory.dir("src/main/java"),
        "-p", "org.ctc.shared.contract"
    )
}
