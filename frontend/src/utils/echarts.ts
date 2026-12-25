import * as echarts from 'echarts/core'
import { BarChart, LineChart, PieChart } from 'echarts/charts'
import {
  GridComponent,
  LegendComponent,
  TitleComponent,
  TooltipComponent,
} from 'echarts/components'
import { CanvasRenderer } from 'echarts/renderers'

// 按需注册：仅用到的 3 种图表 + 4 个组件 + Canvas 渲染器，避免 echarts 全量包进入主 bundle。
echarts.use([
  LineChart,
  BarChart,
  PieChart,
  GridComponent,
  TooltipComponent,
  LegendComponent,
  TitleComponent,
  CanvasRenderer,
])

export { echarts }
export type ChartInstance = ReturnType<typeof echarts.init>
export type ChartOption = echarts.EChartsCoreOption
