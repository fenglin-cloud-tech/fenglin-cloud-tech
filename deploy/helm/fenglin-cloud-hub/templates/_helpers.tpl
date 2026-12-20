{{/*
基础命名与标签。
*/}}
{{- define "fl.name" -}}
{{- default .Chart.Name .Values.nameOverride | trunc 63 | trimSuffix "-" -}}
{{- end -}}

{{- define "fl.fullname" -}}
{{- if .Values.fullnameOverride -}}
{{- .Values.fullnameOverride | trunc 63 | trimSuffix "-" -}}
{{- else -}}
{{- printf "%s" (include "fl.name" .) | trunc 63 | trimSuffix "-" -}}
{{- end -}}
{{- end -}}

{{- define "fl.namespace" -}}
{{- default .Release.Namespace .Values.namespace -}}
{{- end -}}

{{- define "fl.labels" -}}
app.kubernetes.io/name: {{ include "fl.name" . }}
app.kubernetes.io/instance: {{ .Release.Name }}
app.kubernetes.io/version: {{ .Chart.AppVersion | quote }}
app.kubernetes.io/managed-by: {{ .Release.Service }}
app.kubernetes.io/part-of: fenglin-cloud-hub
{{- end -}}

{{- define "fl.selectorLabels" -}}
app.kubernetes.io/name: {{ include "fl.name" . }}
app.kubernetes.io/instance: {{ .Release.Name }}
{{- end -}}

{{/* 镜像地址：允许私有仓库前缀覆盖 */}}
{{- define "fl.image" -}}
{{- $root := index . 0 -}}
{{- $name := index . 1 -}}
{{- $tag := index . 2 -}}
{{- printf "%s%s:%s" ($root.Values.global.imageRegistry | default "") $name ($tag | default $root.Values.global.imageTag) -}}
{{- end -}}

{{/* 通用环境变量（从 ConfigMap/Secret 注入），Deployment 统一 envFrom */}}
{{- define "fl.secretName" -}}
{{- .Values.security.existingSecret | default (printf "%s-security" (include "fl.fullname" .)) -}}
{{- end -}}

{{- define "fl.commonEnvFrom" -}}
- configMapRef:
    name: {{ include "fl.fullname" . }}-common
- secretRef:
    name: {{ include "fl.secretName" . }}
{{- end -}}
