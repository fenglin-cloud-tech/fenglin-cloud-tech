export { default as PageHeader } from './components/PageHeader.vue'
export { default as EmptyGuide } from './components/EmptyGuide.vue'
export { default as GapNotice } from './components/GapNotice.vue'
export { default as IdInput } from './components/IdInput.vue'
export { default as StatCard } from './components/StatCard.vue'
export { default as CrmActivityDialog } from './components/CrmActivityDialog.vue'
export { default as ApprovalFormFields } from './components/ApprovalFormFields.vue'
export { default as RichDocContent } from './components/RichDocContent.vue'
export { useStationMessageSocket, type StationMessagePayload } from './stationMessageSocket'
export { permissionDirective, canUse } from './directives/permission'
export { ID_COLUMN_WIDTH, ID_COLUMN_WIDTH_COMFORT, CODE_COLUMN_WIDTH } from './table'
export { formatDateTime, formatMoney } from './format'
export {
  MAX_CONTENT_BYTES,
  emptyRichDoc,
  editorDomToRichDoc,
  escapeHtml,
  htmlToRichDoc,
  parseRichContent,
  plainToRichDoc,
  richDocToEditorHtml,
  richDocToPlain,
  sanitizeHref,
  sanitizeRichDoc,
  stripMarkup,
  utf8ByteLength,
  type RichBlock,
  type RichCell,
  type RichDoc,
  type RichRun,
  type RichTable,
} from './richDoc'
