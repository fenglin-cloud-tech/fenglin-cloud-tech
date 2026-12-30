package com.fenglin.cloud.integration.catalog;

import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/**
 * 连接器目录领域模型（设计 02 §2、§3.2）。目录是平台级数据，只能新增版本，不可原地修改语义。
 */
public final class CatalogModels {

    private CatalogModels() {
    }

    /**
     * 集成平台记录，作为集成平台域内部传递的数据载体。
     */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record ObjectField(String path, String name, String type, boolean required,
                              boolean pii, String sample, Map<String, String> enumMap) {
        public ObjectField {
            if (enumMap == null) {
                enumMap = Map.of();
            }
        }
    }

    /**
     * 连接器记录，作为集成平台域内部传递的数据载体。
     */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record ConnectorObject(String objectCode, String name, String direction,
                                  String primaryKey, String watermarkField,
                                  List<ObjectField> fields) {
        public ConnectorObject {
            if (fields == null) {
                fields = List.of();
            }
        }

        /**
         * 处理相关数据，入参依次为path 入参。
         *
         * @param path path 入参
         *
         * @return 相关数据
         */
        public ObjectField fieldByPath(String path) {
            return fields.stream().filter(field -> field.path().equals(path)).findFirst()
                    .orElse(null);
        }
    }

    /**
     * 连接器记录，作为集成平台域内部传递的数据载体。
     */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record ConnectorDefinition(String connectorCode, String name, String vendor,
                                      String domain, String protocol, String direction,
                                      List<String> authTypes, String version, String certification,
                                      String status, String description,
                                      List<ConnectorObject> objects) {
        public ConnectorDefinition {
            if (authTypes == null) {
                authTypes = List.of();
            }
            if (objects == null) {
                objects = List.of();
            }
        }

        /**
         * 处理相关数据，入参依次为编码。
         *
         * @param objectCode 编码
         *
         * @return 相关数据
         */
        public ConnectorObject object(String objectCode) {
            return objects.stream()
                    .filter(object -> object.objectCode().equals(objectCode))
                    .findFirst().orElse(null);
        }

        public boolean certified() {
            return "CERTIFIED".equalsIgnoreCase(certification);
        }
    }
}
