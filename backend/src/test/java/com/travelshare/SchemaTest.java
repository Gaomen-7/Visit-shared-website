package com.travelshare;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;

/**
 * 建表验收：P0 九张表在测试库正常创建；红线剪裁（无 report 表、记录/关联表无 deleted 列）不被破坏。
 */
class SchemaTest extends IntegrationTestBase {

    private static final List<String> P0_TABLES = List.of(
            "user", "destination", "article", "tag", "article_tag",
            "comment", "like_record", "collect_record", "carousel");

    @Test
    void allNineP0TablesExistInTestDatabase() {
        List<String> tables = jdbc.queryForList(
                "SELECT LOWER(table_name) FROM information_schema.tables WHERE table_schema = DATABASE()",
                String.class);

        assertThat(tables).containsAll(P0_TABLES);
        assertThat(tables).doesNotContain("report");
    }

    @Test
    void recordAndRelationTablesHaveNoDeletedColumn() {
        for (String table : List.of("like_record", "collect_record", "article_tag")) {
            Integer deletedColumns = jdbc.queryForObject(
                    "SELECT COUNT(*) FROM information_schema.columns "
                            + "WHERE table_schema = DATABASE() AND LOWER(table_name) = ? AND LOWER(column_name) = 'deleted'",
                    Integer.class, table);
            assertThat(deletedColumns).as("%s 不应有 deleted 列", table).isZero();
        }
    }

    @Test
    void uniqueKeysAndCompositePrimaryKeyAreInPlace() {
        Integer likeUnique = jdbc.queryForObject(
                "SELECT COUNT(*) FROM information_schema.statistics "
                        + "WHERE table_schema = DATABASE() AND LOWER(table_name) = 'like_record' "
                        + "AND index_name = 'uk_user_article' AND non_unique = 0",
                Integer.class);
        Integer collectUnique = jdbc.queryForObject(
                "SELECT COUNT(*) FROM information_schema.statistics "
                        + "WHERE table_schema = DATABASE() AND LOWER(table_name) = 'collect_record' "
                        + "AND index_name = 'uk_user_article' AND non_unique = 0",
                Integer.class);
        Integer articleTagPkColumns = jdbc.queryForObject(
                "SELECT COUNT(*) FROM information_schema.statistics "
                        + "WHERE table_schema = DATABASE() AND LOWER(table_name) = 'article_tag' "
                        + "AND index_name = 'PRIMARY'",
                Integer.class);

        assertThat(likeUnique).isEqualTo(2);
        assertThat(collectUnique).isEqualTo(2);
        assertThat(articleTagPkColumns).isEqualTo(2);
    }
}