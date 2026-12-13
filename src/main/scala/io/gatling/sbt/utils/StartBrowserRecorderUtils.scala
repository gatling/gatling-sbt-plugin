/*
 * Copyright 2011-2026 GatlingCorp (https://gatling.io)
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *  http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package io.gatling.sbt.utils

import java.io.File
import java.util.zip.ZipFile

import scala.util.Try

import sbt.complete.DefaultParsers._
import sbt.complete.Parser

/**
 * Arguments and classpath of gatling-browser's recorder (`io.gatling.browser.recorder.BrowserRecorder`). The plugin doesn't depend on gatling-browser: the
 * recorder comes from the project's classpath, and its arguments are passed as typed, so that the options of later gatling-browser versions work too.
 */
private[gatling] object StartBrowserRecorderUtils {
  val MainClass = "io.gatling.browser.recorder.BrowserRecorder"

  private val MainClassFile = MainClass.replace('.', '/') + ".class"

  val ProjectOption = "--project"

  /**
   * The recorder's options, only offered as completions.
   */
  val browserRecorderOpts: Set[String] = Set(
    "--url",
    "--name",
    "--package",
    ProjectOption,
    "--language",
    "--sources",
    "--recordings",
    "--resources",
    "--from",
    "--list-steps",
    "--repair",
    "--no-validate",
    "--mask",
    "--viewport",
    "--think-time-cap",
    "--api-window",
    "--headless",
    "--channel",
    "--test-id-attribute"
  )

  /**
   * Any space-delimited arguments, a quoted argument (e.g. `--mask "Order #123"`) being passed without its quotes. The recorder's options are offered as
   * completions, but any argument is accepted: the recorder validates them.
   */
  val argumentsParser: Parser[Seq[String]] =
    (token(Space) ~> token(StringBasic.examples(browserRecorderOpts, check = false))).*.map(_.toList)

  /**
   * The user's arguments, plus `--project` set to ''projectDirectory'' when the user didn't give it. The recorder keeps the last value of a repeated option, so
   * blindly appending it would override the user's value.
   */
  def withProject(args: Seq[String], projectDirectory: File): Seq[String] =
    if (args.contains(ProjectOption)) args else args ++ List(ProjectOption, projectDirectory.getPath)

  /**
   * Whether the recorder's main class is in one of the ''classpath'' directories or jars.
   */
  def isRecorderOnClasspath(classpath: Seq[File]): Boolean =
    classpath.exists { element =>
      if (element.isDirectory) new File(element, MainClassFile).isFile
      else
        element.isFile && Try(new ZipFile(element)).toOption.exists { jar =>
          try jar.getEntry(MainClassFile) != null
          finally jar.close()
        }
    }

  /**
   * The error when the recorder isn't on the classpath of ''dependencyConfiguration'' (e.g. `test`).
   */
  def missingRecorderMessage(dependencyConfiguration: String): String =
    s"""gatling-browser's recorder ($MainClass) isn't on the classpath. Add gatling-browser to your dependencies, e.g. in build.sbt:
       |libraryDependencies += "io.gatling" % "gatling-browser" % "<version>" % "$dependencyConfiguration"""".stripMargin
}
