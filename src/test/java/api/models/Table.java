package api.models;

import api.utils.TestDataReader;

/** The body of a table request. */
public record Table(String label, int seats, String area) {

    public static Table valid() { return TestDataReader.readAs("tables.json", "valid", Table.class); }

    public static Table changed() { return TestDataReader.readAs("tables.json", "changed", Table.class); }

    public Table withSeats(int value) { return new Table(label, value, area); }
}
