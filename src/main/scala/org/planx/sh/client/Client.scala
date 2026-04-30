package org.planx.sh.client

import org.planx.sh.services.PlanningServices

object Client extends App {
  // Accept domain name from command line arguments
  val domainName = if (args.length > 0) args(0) else "basic"
  PlanningServices.planWithGivenDomainAndProblemNamePrintPlans(domainName, "problem", 1)
}