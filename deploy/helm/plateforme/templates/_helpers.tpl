{{- define "plateforme.labels" -}}
app.kubernetes.io/part-of: tournees
app.kubernetes.io/managed-by: {{ .Release.Service }}
helm.sh/chart: {{ .Chart.Name }}-{{ .Chart.Version }}
{{- end }}

{{- define "plateforme.volume" -}}
- metadata:
    name: donnees
  spec:
    accessModes: ["ReadWriteOnce"]
    {{- with .racine.Values.stockageClasse }}
    storageClassName: {{ . }}
    {{- end }}
    resources:
      requests:
        storage: {{ .taille }}
{{- end }}

{{- define "plateforme.motDePasse" -}}
valueFrom:
  secretKeyRef:
    name: {{ .racine.Values.secret }}
    key: {{ .cle }}
{{- end }}
