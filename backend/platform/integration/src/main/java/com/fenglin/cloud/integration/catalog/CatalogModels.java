package com.fenglin.cloud.integration.catalog;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.util.List;
import java.util.Map;

/**
 * 连接器目录领域模型（设计 02 §2、§3.2）。目录是平台级数据，只能新增版本，不可原地修改语义。
 */
public final class CatalogModels {

    private CatalogModels() {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record ObjectField(String path, String name, String type, boolean required,
                              boolean pii, String sample, Map<String, String> enumMap) {
        public ObjectField {
            if (enumMap == null) {
                enumMap = Map.of();
            }
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record ConnectorObject(String objectCode, String name, String direction,
                                  String primaryKey, String watermarkField,
                                  List<ObjectField> fields) {
        public ConnectorObject {
            if (fields == null) {
                fields = List.of();
            }
        }

        public ObjectField fieldByPath(String path) {
            return fields.stream().filter(field -> field.path().equals(path)).findFirst()
                    .orElse(null);
        }
    }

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
