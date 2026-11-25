package uz.kidstoon.domain.type;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.hibernate.engine.spi.SharedSessionContractImplementor;
import org.hibernate.type.SqlTypes;
import org.hibernate.usertype.UserType;

import java.io.Serializable;
import java.lang.reflect.Method;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Custom Hibernate UserType mapping List<String> to PostgreSQL JSONB without colliding
 * with Hibernate 6's BasicTypeRegistry registration for List<String> TEXT[] columns.
 */
public class JsonStringListType implements UserType<List<String>> {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final TypeReference<List<String>> LIST_TYPE = new TypeReference<>() {};

    @Override
    public int getSqlType() {
        return SqlTypes.JSON;
    }

    @Override
    @SuppressWarnings("unchecked")
    public Class<List<String>> returnedClass() {
        return (Class<List<String>>) (Class<?>) List.class;
    }

    @Override
    public boolean equals(List<String> x, List<String> y) {
        return Objects.equals(x, y);
    }

    @Override
    public int hashCode(List<String> x) {
        return Objects.hashCode(x);
    }

    @Override
    public List<String> nullSafeGet(ResultSet rs, int position, SharedSessionContractImplementor session, Object owner)
            throws SQLException {
        String raw = rs.getString(position);
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return MAPPER.readValue(raw, LIST_TYPE);
        } catch (Exception e) {
            throw new SQLException("Failed to deserialize JSONB string list", e);
        }
    }

    @Override
    public void nullSafeSet(PreparedStatement st, List<String> value, int index, SharedSessionContractImplementor session)
            throws SQLException {
        if (value == null) {
            st.setNull(index, Types.OTHER);
            return;
        }
        try {
            String json = MAPPER.writeValueAsString(value);
            try {
                Class<?> pgObjectClass = Class.forName("org.postgresql.util.PGobject");
                Object pgObject = pgObjectClass.getDeclaredConstructor().newInstance();
                Method setType = pgObjectClass.getMethod("setType", String.class);
                Method setValue = pgObjectClass.getMethod("setValue", String.class);
                setType.invoke(pgObject, "jsonb");
                setValue.invoke(pgObject, json);
                st.setObject(index, pgObject);
            } catch (ClassNotFoundException ignored) {
                st.setObject(index, json, Types.VARCHAR);
            }
        } catch (Exception e) {
            throw new SQLException("Failed to serialize JSONB string list", e);
        }
    }

    @Override
    public List<String> deepCopy(List<String> value) {
        return value == null ? null : new ArrayList<>(value);
    }

    @Override
    public boolean isMutable() {
        return true;
    }

    @Override
    public Serializable disassemble(List<String> value) {
        return value == null ? null : new ArrayList<>(value);
    }

    @Override
    @SuppressWarnings("unchecked")
    public List<String> assemble(Serializable cached, Object owner) {
        return cached == null ? null : new ArrayList<>((List<String>) cached);
    }
}
