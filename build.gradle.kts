plugins {
    id("java-library")
    `maven-publish`
    id("xyz.jpenilla.run-paper") version "3.1.0"
}

repositories {
    mavenCentral()
    maven("https://jitpack.io")
    maven("https://repo.papermc.io/repository/maven-public/")
}

dependencies {
    implementation("com.github.DRAGNIL68:Packer:d7bb7af0cf")
    compileOnly("io.papermc.paper:paper-api:26.3.build.243-stable")
    // Optional Kokonut-Core main menu and title services.
    compileOnly(files(providers.gradleProperty("kokonutCoreJar").orElse("../Kokonut_Core/build/libs/Kokonut-Core-cbt-1.0.jar")))
    // Optional Kokonut-Mail mailbox (main menu 우편함 button).
    compileOnly(files(providers.gradleProperty("kokonutMailJar").orElse("../Kokonut_Mail/build/libs/Kokonut-Mail-cbt-1.0.jar")))
    // Optional Kokonut-Accessories accessory and costume screen (main menu 장비 button).
    compileOnly(files(providers.gradleProperty("accessoriesJar").orElse("../Kokonut_Accessories/build/libs/Kokonut-Accessories-cbt-1.0.jar")))
    // Optional kokonut_damage skins (꾸미기 데미지 스킨 tab): its public API module.
    compileOnly(files(providers.gradleProperty("damageApiJar").orElse("../Kokonut_Damage/api/build/libs/api-cbt-1.0.jar")))
    // Optional kokonut_particle move effects (꾸미기 잔상 tab): its MoveEffectService.
    compileOnly(files(providers.gradleProperty("particleJar").orElse("../Kokonut_Particle/build/libs/kokonut_particle-cbt-1.0.jar")))
    // Optional Kokonut_Pets (MCPets fork): /펫 opens the CoreUi pet screen. Built first by buildUi (buildPets).
    compileOnly(files(providers.gradleProperty("petsJar").orElse("../Kokonut_Pets/build/libs/Kokonut_Pets-cbt-1.0.jar")))
    // Optional Nexo: the furniture workbench gives its pieces as Nexo items. Never bundled.
    compileOnly(files(providers.gradleProperty("nexoJar").orElse("D:/egoverse/home1/plugins/nexo-1.29.1.jar")))
    // Optional Kokonut_Model (BetterModel fork): 감정표현 휠 plays player2 animations. Never bundled.
    compileOnly(files(providers.gradleProperty("kokonutModelJar").orElse("../Kokonut_Model/build/libs/Kokonut_Model-3.7.0.jar")))
    // Netty (bundled in the server): 감정표현 G 키 휠을 접속할 때 플레이어별로 바꿔 보내는 처리기 (EmoteDialogSwap).
    compileOnly(files(
        providers.gradleProperty("nettyTransportJar").orElse("D:/egoverse/home1/libraries/io/netty/netty-transport/4.2.16.Final/netty-transport-4.2.16.Final.jar"),
        providers.gradleProperty("nettyCommonJar").orElse("D:/egoverse/home1/libraries/io/netty/netty-common/4.2.16.Final/netty-common-4.2.16.Final.jar")))
    // Optional BetterHud (Kokonut_HUD) shader integration; resolved from the server at runtime.
    testImplementation("org.junit.jupiter:junit-jupiter:5.11.4")
    testImplementation("io.papermc.paper:paper-api:26.3.build.243-stable")
    testImplementation(files(providers.gradleProperty("kokonutCoreJar").orElse("../Kokonut_Core/build/libs/Kokonut-Core-cbt-1.0.jar")))
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
    compileOnly(files(providers.gradleProperty("betterHudApiJar").orElse("../Kokonut_HUD/api/build/libs/betterhud-api-cbt-1.0.jar")))
}

// 저장소에 넣지 않는 그림 (local-assets.txt, README "저장소에 없는 그림")
val localAssets = layout.projectDirectory.file("local-assets.txt").asFile.readLines()
    .filter { it.isNotBlank() && !it.startsWith("#") }.map { it.substringBefore(' ') }
val localAssetsDir = file(providers.gradleProperty("localAssetsDir").orElse("../../local-assets/kokonut_ui").get())
val resourcesOut = layout.buildDirectory.dir("resources/main")

/** 그림이 빠졌으면 알린다. -PrequireLocalAssets 를 붙이면 (배포용 빌드) 실패한다. */
val checkLocalAssets = tasks.register("checkLocalAssets") {
    dependsOn(tasks.processResources)
    val required = providers.gradleProperty("requireLocalAssets").isPresent
    // 설정 캐시에 스크립트가 딸려 들어가지 않게 값만 넘긴다
    val names = localAssets
    val out = resourcesOut
    val from = localAssetsDir
    doLast {
        val missing = names.filterNot { out.get().file(it).asFile.isFile }
        if (missing.isEmpty()) return@doLast
        val text = "저장소에 없는 그림 ${missing.size}개가 빠졌습니다 (localAssetsDir = $from):\n" +
                missing.joinToString("\n") { "  $it" } + "\n이 JAR 는 서버에 넣지 마세요. README \"저장소에 없는 그림\""
        if (required) throw GradleException(text)
        logger.warn("경고: $text")
    }
}
tasks.jar { dependsOn(checkLocalAssets) }

val collectPluginArtifact = tasks.register<Copy>("collectPluginArtifact") {
    dependsOn(tasks.jar)
    // 그림이 빠진 JAR 는 배포용 plugin 폴더에 모으지 않는다
    val names = localAssets
    val out = resourcesOut
    onlyIf("저장소에 없는 그림이 모두 있음") { names.all { out.get().file(it).asFile.isFile } }
    from(tasks.jar.flatMap { it.archiveFile })
    into(layout.projectDirectory.dir("../plugin"))
}
tasks.jar { finalizedBy(collectPluginArtifact) }
base { archivesName.set("Kokonut_UI") }

java {
    toolchain.languageVersion = JavaLanguageVersion.of(25)
    withSourcesJar()
}

publishing {
    publications {
        create<MavenPublication>("mavenJava") {
            from(components["java"])
        }
    }
}

tasks.withType<JavaCompile>().configureEach {
    options.release = 25
}

tasks {
    test {
        useJUnitPlatform()
    }
    runServer {
        minecraftVersion("26.3")
        jvmArgs("-Xms2G", "-Xmx2G")
    }

    processResources {
        val props = mapOf("version" to version)
        inputs.properties(props)
        filesMatching("plugin.yml") {
            expand(props)
        }
        duplicatesStrategy = DuplicatesStrategy.EXCLUDE
        from(localAssetsDir) { include(localAssets) }
    }
    jar {
        duplicatesStrategy = DuplicatesStrategy.EXCLUDE
        from(configurations.runtimeClasspath.get().map { if (it.isDirectory) it else zipTree(it) })
        exclude("META-INF/*.SF", "META-INF/*.RSA", "META-INF/*.DSA")
    }
}
