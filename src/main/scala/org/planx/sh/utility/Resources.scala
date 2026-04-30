package org.planx.sh.utility

import java.io.InputStream

object Resources {
  final val repositoryPath = getClass.getResource("/repository").getPath
  
  // Get domain file as InputStream (works with both file system and JAR)
  def getDomainStream(domain: String, extension: String = ".hpdl"): InputStream = {
    getClass.getResourceAsStream(s"/repository/$domain/$domain$extension")
  }
  
  // Get problem file as InputStream (works with both file system and JAR)
  def getProblemStream(domain: String, problem: String, extension: String = ".hpdl"): InputStream = {
    getClass.getResourceAsStream(s"/repository/$domain/$problem$extension")
  }
  
  // Legacy methods for backward compatibility (try to get path, fallback to stream)
  def getDomainPath(domain: String): String = {
    val resource = getClass.getResource(s"/repository/$domain/$domain.hpdl")
    if (resource != null) resource.getPath else s"/repository/$domain/$domain.hpdl"
  }
  
  def getDomain(domain: String): InputStream = getClass.getResourceAsStream(s"/repository/$domain/$domain")
  
  def getProblemPath(domain: String, problem: String): String = {
    val resource = getClass.getResource(s"/repository/$domain/$problem.hpdl")
    if (resource != null) resource.getPath else s"/repository/$domain/$problem.hpdl"
  }
}
