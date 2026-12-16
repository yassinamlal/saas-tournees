{{- define "tournees.labels" -}}
app.kubernetes.io/part-of: tournees
app.kubernetes.io/managed-by: {{ .Release.Service }}
app.kubernetes.io/instance: {{ .Release.Name }}
helm.sh/chart: {{ .Chart.Name }}-{{ .Chart.Version }}
{{- end }}

{{- define "tournees.selecteur" -}}
app.kubernetes.io/instance: {{ .racine.Release.Name }}
app.kubernetes.io/name: {{ .composant }}
{{- end }}

{{- define "tournees.image" -}}
{{- $racine := .racine -}}
{{- $tag := $racine.Values.images.tag | default $racine.Chart.AppVersion -}}
{{- if $racine.Values.images.registre -}}
{{ $racine.Values.images.registre }}/{{ .nom }}:{{ $tag }}
{{- else -}}
{{ .nom }}:{{ $tag }}
{{- end -}}
{{- end }}

{{/* Sécurité commune aux conteneurs : sans root, système de fichiers en lecture seule */}}
{{- define "tournees.securiteConteneur" -}}
allowPrivilegeEscalation: false
readOnlyRootFilesystem: true
runAsNonRoot: true
capabilities:
  drop: ["ALL"]
seccompProfile:
  type: RuntimeDefault
{{- end }}
