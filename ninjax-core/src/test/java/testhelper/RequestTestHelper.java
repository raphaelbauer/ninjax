package testhelper;

import java.util.List;
import java.util.Locale;
import org.r10r.ninjax.core.Request;
import org.r10r.ninjax.core.Result;
import org.r10r.ninjax.core.Router;

public class RequestTestHelper {

    /**
     * A request for requestPath with the path parameters of the given route.
     */
    public static Request createTestRequest(String routePath, String httpMethod, String requestPath) {
        var pathParameters = new Router.Route(httpMethod, routePath, request -> Result.ok(), List.of())
                .match(requestPath)
                .orElseThrow(() -> new IllegalArgumentException(requestPath + " does not match " + routePath));

        return Request.builder()
                .httpMethod(httpMethod)
                .requestPath(requestPath)
                .pathParameters(pathParameters)
                .locale(Locale.ENGLISH)
                .build();
    }

}
