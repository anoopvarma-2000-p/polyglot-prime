package org.techbd.service.http.hub.prime.ux;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.client.authentication.OAuth2AuthenticationToken;
import org.springframework.security.oauth2.core.user.DefaultOAuth2User;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.techbd.service.http.PermissionService;
import org.techbd.service.http.hub.prime.route.RouteMapping;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;

@Controller
@Tag(name = "Tech by Design Hub Docs API")
public class DocsController {
    private final Presentation presentation;
    private final PermissionService permissionService;

    public DocsController(final Presentation presentation, final PermissionService permissionService) {
        this.presentation = presentation;
        this.permissionService = permissionService;
    }

    @RouteMapping(label = "Documentation", siblingOrder = 50)
    @GetMapping("/docs")
    public String docs(HttpServletRequest request) {
  Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
    if (authentication instanceof OAuth2AuthenticationToken token
            && token.getPrincipal() instanceof DefaultOAuth2User user) {

        String authProvider = (String) user.getAttribute("authProvider");

        if ("github".equalsIgnoreCase(authProvider)) {
            return "redirect:/docs/swagger-ui/techbd-api";
        }
    }

    return "redirect:" +
            permissionService.getDefaultRoute("/docs", request);
    }

    @RouteMapping(label = "Tech by Design Hub", title = "Business and Technology Documentation", siblingOrder = 0)
    @GetMapping("/docs/techbd-hub")
    public String techbdHub(final Model model, final HttpServletRequest request) {
        return presentation.populateModel("page/docs/techbd-hub", model, request);
    }

    @RouteMapping(label = "SHIN-NY FHIR IG", title = "SHIN-NY FHIR Implementation Guide (IG)", siblingOrder = 9)
    @GetMapping("/docs/shinny-fhir-ig")
    public String shinnyFhirIg(final Model model, final HttpServletRequest request) {
        return presentation.populateModel("page/docs/fhir-ig", model, request);
    }

    @RouteMapping(label = "OpenAPI UI", title = "TechBD OpenAPI Documentation", siblingOrder = 10)
    @GetMapping("/docs/swagger-ui")
    public String swaggerUI(final Model model, final HttpServletRequest request) {
        return "redirect:/docs/swagger-ui/techbd-api";
    }

    @RouteMapping(label = "Tech by Design OpenAPI UI", title = "TechBD OpenAPI Documentation", siblingOrder = 10)
    @GetMapping("/docs/swagger-ui/techbd-api")
    public String techBdSwaggerUI(final Model model, final HttpServletRequest request) {
        return presentation.populateModel("page/docs/swagger-ui/techbd-api", model, request);
    }


    @RouteMapping(label = "Announcements", title = "Announcements", siblingOrder = 30)
    @GetMapping("/docs/announcements")
    public String announcements(final Model model, final HttpServletRequest request) {


        String isOneuptimeUrl = String.valueOf(System.getenv("ONEUPTIME_ANNOUNCEMENT_URL"));

        model.addAttribute("iframeUrl", isOneuptimeUrl);

        return presentation.populateModel("page/docs/announcements", model, request);
    }

}
