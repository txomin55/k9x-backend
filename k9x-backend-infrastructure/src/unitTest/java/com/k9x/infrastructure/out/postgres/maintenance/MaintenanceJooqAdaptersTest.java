package com.k9x.infrastructure.out.postgres.maintenance;

import com.k9x.application.maintenance.port.payload.UpdateMaintenancePersistencePayload;
import org.jooq.DSLContext;
import org.jooq.Record1;
import org.jooq.Result;
import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.jooq.impl.SQLDataType;
import org.jooq.tools.jdbc.MockConnection;
import org.jooq.tools.jdbc.MockDataProvider;
import org.jooq.tools.jdbc.MockResult;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

class MaintenanceJooqAdaptersTest {

    private final AtomicReference<String> capturedSql = new AtomicReference<>();
    private final AtomicReference<Object[]> capturedBindings = new AtomicReference<>();

    private DSLContext dsl(Long since, boolean row) {
        MockDataProvider provider = ctx -> {
            capturedSql.set(ctx.sql());
            capturedBindings.set(ctx.bindings());
            DSLContext create = DSL.using(SQLDialect.POSTGRES);
            Result<Record1<Long>> result = create.newResult(DSL.field("since", SQLDataType.BIGINT));
            if (row) {
                Record1<Long> record = create.newRecord(DSL.field("since", SQLDataType.BIGINT));
                record.value1(since);
                result.add(record);
            }
            return new MockResult[]{new MockResult(1, result)};
        };
        return DSL.using(new MockConnection(provider), SQLDialect.POSTGRES);
    }

    @Test
    void reads_since_from_the_single_row() {
        assertThat(new GetMaintenanceJooqAdapter(dsl(42L, true)).getMaintenanceSince()).isEqualTo(42L);
        assertThat(capturedSql.get()).contains("\"k9x\".\"maintenance\"").contains("\"since\"");
        assertThat(capturedBindings.get()).containsExactly(1);
    }

    @Test
    void a_null_since_or_no_row_at_all_is_off() {
        assertThat(new GetMaintenanceJooqAdapter(dsl(null, true)).getMaintenanceSince()).isNull();
        assertThat(new GetMaintenanceJooqAdapter(dsl(null, false)).getMaintenanceSince()).isNull();
    }

    @Test
    void writes_by_upserting_the_single_row() {
        new UpdateMaintenanceJooqAdapter(dsl(null, false)).updateMaintenance(new UpdateMaintenancePersistencePayload(7L));

        assertThat(capturedSql.get())
                .contains("insert into \"k9x\".\"maintenance\"")
                .contains("on conflict")
                .contains("do update");
        assertThat(Arrays.asList(capturedBindings.get())).containsExactly(1, 7L, 7L);
    }

    @Test
    void turning_it_off_writes_a_null_since() {
        new UpdateMaintenanceJooqAdapter(dsl(null, false)).updateMaintenance(new UpdateMaintenancePersistencePayload(null));

        assertThat(Arrays.asList(capturedBindings.get())).containsExactly(1, null, null);
    }
}
