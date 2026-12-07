package com.fenglin.workflow.service;

import com.fenglin.workflow.web.dto.WorkflowValidationResult;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;
import org.xml.sax.InputSource;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import java.io.StringReader;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 轻量 BPMN XML 结构校验：不依赖部署即可在前端设计器保存草稿前给出错误。
 * 全量语义校验仍由发布时的 Flowable 部署完成。
 */
final class BpmnXmlValidator {

    private static final Set<String> FLOW_NODES = Set.of(
            "startEvent", "endEvent", "userTask", "serviceTask", "scriptTask", "manualTask",
            "businessRuleTask", "sendTask", "receiveTask", "callActivity", "subProcess",
            "exclusiveGateway", "parallelGateway", "inclusiveGateway", "eventBasedGateway",
            "complexGateway", "intermediateCatchEvent", "intermediateThrowEvent", "boundaryEvent");

    private BpmnXmlValidator() {
    }

    static WorkflowValidationResult validate(String processKey, String bpmnXml) {
        List<String> errors = new ArrayList<>();
        List<String> warnings = new ArrayList<>();
        if (processKey == null || processKey.isBlank()) {
            errors.add("processKey 不能为空");
        }
        if (bpmnXml == null || bpmnXml.isBlank()) {
            errors.add("BPMN XML 不能为空");
            return new WorkflowValidationResult(false, errors, warnings, 0, 0);
        }
        Document document;
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setNamespaceAware(true);
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
            factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
            factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "");
            factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");
            factory.setXIncludeAware(false);
            factory.setExpandEntityReferences(false);
            document = factory.newDocumentBuilder().parse(new InputSource(new StringReader(bpmnXml)));
        } catch (Exception ex) {
            errors.add("XML 解析失败: " + ex.getMessage());
            return new WorkflowValidationResult(false, errors, warnings, 0, 0);
        }

        Element process = findProcess(document, processKey, errors);
        if (process == null) {
            return new WorkflowValidationResult(false, errors, warnings, 0, 0);
        }
        if (!"true".equalsIgnoreCase(process.getAttribute("isExecutable"))) {
            errors.add("流程 process 必须设置 isExecutable=\"true\"");
        }

        Map<String, Element> nodeById = new HashMap<>();
        List<Element> sequenceFlows = new ArrayList<>();
        int startCount = 0;
        int endCount = 0;
        NodeList children = process.getChildNodes();
        for (int i = 0; i < children.getLength(); i++) {
            Node node = children.item(i);
            if (node.getNodeType() != Node.ELEMENT_NODE) {
                continue;
            }
            String local = node.getLocalName() == null ? node.getNodeName() : node.getLocalName();
            Element element = (Element) node;
            if ("sequenceFlow".equals(local)) {
                sequenceFlows.add(element);
                continue;
            }
            if (!FLOW_NODES.contains(local)) {
                continue;
            }
            String id = element.getAttribute("id");
            if (id.isBlank()) {
                errors.add("节点缺少 id: " + local);
                continue;
            }
            if (nodeById.putIfAbsent(id, element) != null) {
                errors.add("节点 id 重复: " + id);
            }
            if ("startEvent".equals(local)) {
                startCount++;
            }
            if ("endEvent".equals(local)) {
                endCount++;
            }
        }
        if (startCount == 0) {
            errors.add("至少需要 1 个 startEvent");
        }
        if (endCount == 0) {
            errors.add("至少需要 1 个 endEvent");
        }
        if (nodeById.isEmpty()) {
            errors.add("未识别到可执行流程节点");
        }

        Map<String, List<Element>> outgoingByNode = new HashMap<>();
        Set<String> flowIds = new LinkedHashSet<>();
        for (Element flow : sequenceFlows) {
            String flowId = flow.getAttribute("id");
            if (flowId.isBlank()) {
                errors.add("连线缺少 id");
            } else if (!flowIds.add(flowId)) {
                errors.add("连线 id 重复: " + flowId);
            }
            String sourceRef = flow.getAttribute("sourceRef");
            String targetRef = flow.getAttribute("targetRef");
            if (sourceRef.isBlank() || !nodeById.containsKey(sourceRef)) {
                errors.add("连线 " + flowId + " 的 sourceRef 不存在: " + sourceRef);
            }
            if (targetRef.isBlank() || !nodeById.containsKey(targetRef)) {
                errors.add("连线 " + flowId + " 的 targetRef 不存在: " + targetRef);
            }
            if (!sourceRef.isBlank()) {
                outgoingByNode.computeIfAbsent(sourceRef, key -> new ArrayList<>()).add(flow);
            }
        }

        for (Map.Entry<String, Element> entry : nodeById.entrySet()) {
            String id = entry.getKey();
            String local = entry.getValue().getLocalName() == null
                    ? entry.getValue().getNodeName() : entry.getValue().getLocalName();
            List<Element> outgoing = outgoingByNode.getOrDefault(id, List.of());
            if ("startEvent".equals(local) && outgoing.isEmpty()) {
                errors.add("开始节点 " + id + " 缺少出线");
            }
            if ("endEvent".equals(local) && !hasIncoming(sequenceFlows, id)) {
                errors.add("结束节点 " + id + " 缺少入线");
            }
            if ("exclusiveGateway".equals(local) && outgoing.size() > 1) {
                String defaultFlow = entry.getValue().getAttribute("default");
                for (Element flow : outgoing) {
                    String flowId = flow.getAttribute("id");
                    boolean isDefault = !defaultFlow.isBlank() && defaultFlow.equals(flowId);
                    if (!isDefault && !hasCondition(flow)) {
                        errors.add("排他网关 " + id + " 的分支 " + flowId
                                + " 缺少条件表达式，且未声明为 default");
                    }
                }
            }
        }

        return new WorkflowValidationResult(errors.isEmpty(), errors, warnings,
                nodeById.size(), sequenceFlows.size());
    }

    private static Element findProcess(Document document, String processKey, List<String> errors) {
        NodeList processes = document.getElementsByTagNameNS("*", "process");
        if (processes.getLength() == 0) {
            errors.add("未找到 BPMN process 元素");
            return null;
        }
        Element fallback = null;
        for (int i = 0; i < processes.getLength(); i++) {
            Element candidate = (Element) processes.item(i);
            if (fallback == null) {
                fallback = candidate;
            }
            if (processKey != null && processKey.equals(candidate.getAttribute("id"))) {
                return candidate;
            }
        }
        if (processKey == null || processKey.isBlank()) {
            return fallback;
        }
        errors.add("processKey 与 BPMN process id 不一致: "
                + fallback.getAttribute("id"));
        return null;
    }

    private static boolean hasIncoming(List<Element> flows, String nodeId) {
        for (Element flow : flows) {
            if (nodeId.equals(flow.getAttribute("targetRef"))) {
                return true;
            }
        }
        return false;
    }

    private static boolean hasCondition(Element flow) {
        NodeList children = flow.getChildNodes();
        for (int i = 0; i < children.getLength(); i++) {
            Node node = children.item(i);
            if (node.getNodeType() != Node.ELEMENT_NODE) {
                continue;
            }
            String local = node.getLocalName() == null ? node.getNodeName() : node.getLocalName();
            if ("conditionExpression".equals(local) && !node.getTextContent().isBlank()) {
                return true;
            }
        }
        return false;
    }
}
