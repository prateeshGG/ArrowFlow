import dev.detekt.gradle.extensions.DetektExtension
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.configure
import org.jlleitschuh.gradle.ktlint.KtlintExtension

class QualityConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) {
        with(target) {
            with(pluginManager) {
                apply("dev.detekt")
                apply("org.jlleitschuh.gradle.ktlint")
            }
            extensions.configure<DetektExtension> {
                toolVersion.set(libs.findVersion("detekt").get().requiredVersion)
                config.setFrom(rootProject.layout.projectDirectory.file("config/detekt/detekt.yml"))
                buildUponDefaultConfig.set(true)
                parallel.set(true)
            }
            extensions.configure<KtlintExtension> {
                version.set(libs.findVersion("ktlintEngine").get().requiredVersion)
                android.set(pluginManager.hasPlugin("com.android.base"))
                ignoreFailures.set(false)
            }
            dependencies.add("ktlintRuleset", libs.findLibrary("ktlint-composeRules").get())
        }
    }
}
