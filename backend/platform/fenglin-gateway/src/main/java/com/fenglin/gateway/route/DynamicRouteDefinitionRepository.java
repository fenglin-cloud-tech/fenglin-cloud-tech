package com.fenglin.gateway.route;

import org.springframework.cloud.gateway.config.GatewayProperties;
import org.springframework.cloud.gateway.filter.FilterDefinition;
import org.springframework.cloud.gateway.handler.predicate.PredicateDefinition;
import org.springframework.cloud.gateway.route.RouteDefinition;
import org.springframework.cloud.gateway.route.RouteDefinitionRepository;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.net.URI;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 动态路由仓库：以 application.yml 的 spring.cloud.gateway.routes 为兜底，
 * 叠加控制面快照中的已发布路由（同 id 时数据库覆盖 YAML），使管理端发布/回滚后无需重启即可生效。
 *
 * <p>该 Bean 存在时 Spring Cloud Gateway 不再创建 PropertiesRouteDefinitionLocator 与
 * InMemoryRouteDefinitionRepository，YAML 路由由本类自行并入。</p>
 */
@Component
public class DynamicRouteDefinitionRepository implements RouteDefinitionRepository {

    private final GatewayProperties properties;
    private final GatewaySnapshotStore snapshotStore;

    public DynamicRouteDefinitionRepository(GatewayProperties properties, GatewaySnapshotStore snapshotStore) {
        this.properties = properties;
        this.snapshotStore = snapshotStore;
    }

    @Override
    public Flux<RouteDefinition> getRouteDefinitions() {
        Map<String, RouteDefinition> merged = new LinkedHashMap<>();
        for (RouteDefinition definition : properties.getRoutes()) {
            merged.put(definition.getId(), definition);
        }
        for (GatewaySnapshot.Route route : snapshotStore.current().routes()) {
            merged.put(route.id(), toDefinition(route));
        }
        return Flux.fromIterable(merged.values());
    }

    @Override
    public Mono<Void> save(Mono<RouteDefinition> route) {
        return Mono.error(new UnsupportedOperationException("路由请通过管理端发布，网关不接收本地写入"));
    }

    @Override
    public Mono<Void> delete(Mono<String> routeId) {
        return Mono.error(new UnsupportedOperationException("路由请通过管理端删除，网关不接收本地删除"));
    }

    private RouteDefinition toDefinition(GatewaySnapshot.Route route) {
        RouteDefinition definition = new RouteDefinition();
        definition.setId(route.id());
        definition.setUri(URI.create(route.uri()));
        definition.setOrder(route.order());
        List<PredicateDefinition> predicates = new ArrayList<>();
        for (GatewaySnapshot.Predicate predicate : route.predicates()) {
            PredicateDefinition parsed = new PredicateDefinition();
            parsed.setName(predicate.name());
            if (predicate.args() != null) {
                parsed.getArgs().putAll(predicate.args());
            }
            predicates.add(parsed);
        }
        definition.setPredicates(predicates);
        List<FilterDefinition> filters = new ArrayList<>();
        for (GatewaySnapshot.Filter filter : route.filters()) {
            FilterDefinition parsed = new FilterDefinition();
            parsed.setName(filter.name());
            if (filter.args() != null) {
                parsed.getArgs().putAll(filter.args());
            }
            filters.add(parsed);
        }
        definition.setFilters(filters);
        return definition;
    }
}
