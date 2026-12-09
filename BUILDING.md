# Bloody-Sever-II

源码来源：bloody-sever2-1.20.1

用 JDK 17，从当前版本目录运行 Gradle Wrapper。构建配置以 build.gradle 为准。

Forge：net.minecraftforge:forge:1.20.1-47.4.4（默认值）

从授权渠道获取依赖，并将以下版本放到本目录的 libs 文件夹。
epic-fight-20.14.17-mc1.20.1-forge.jar；启用 taczQA 或 womQA 时分别需 tacz-forge-1.20.1-1.2.0-hotfix.jar、wom-20.1.8.5.6.jar

构建脚本中的本地依赖声明

    implementation fg.deobf('local:epic-fight:' + (project.findProperty('epicFightVersion') ?: '20.14.17') + '-mc1.20.1-forge')
    if (project.hasProperty('taczQA')) implementation fg.deobf('local:tacz-forge-1.20.1:1.2.0-hotfix')
    if(project.hasProperty('womQA')) implementation fg.deobf('local:wom:20.1.8.5.6')
