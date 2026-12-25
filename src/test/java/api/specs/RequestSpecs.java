package api.specs;

import io.qameta.allure.restassured.AllureRestAssured;
import io.restassured.builder.RequestSpecBuilder;
import io.restassured.http.ContentType;
import io.restassured.specification.RequestSpecification;

/** Reusable request settings. The base URI comes from BaseTest. */
public final class RequestSpecs {

    private RequestSpecs() {}

    public static RequestSpecification json() {
        return new RequestSpecBuilder().setContentType(ContentType.JSON).build();
    }

    /** Also records the request and its response in the Allure report. */
    public static RequestSpecification jsonWithReport() {
        return new RequestSpecBuilder().setContentType(ContentType.JSON).addFilter(new AllureRestAssured()).build();
    }
}
