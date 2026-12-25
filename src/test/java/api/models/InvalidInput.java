package api.models;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

/** One way to spoil a valid body, and the field the API must name when it refuses it. */
public record InvalidInput(String field, String problem, ObjectNode change) {

    /** The valid body as JSON, with the change applied. */
    public String applyTo(Object validBody) {
        ObjectNode body = JsonMapper.shared().valueToTree(validBody);
        change.properties().forEach(property -> body.set(property.getKey(), (JsonNode) property.getValue()));
        return body.toString();
    }

    @Override
    public String toString() { return field + " " + problem; }
}
