import { Component, DestroyRef, ElementRef, effect, inject, input, viewChild } from '@angular/core';
import { Chart, ChartConfiguration, registerables } from 'chart.js';

Chart.register(...registerables);

@Component({
  selector: 'app-chart',
  template: `<div class="chart-box"><canvas #canvas role="img" [attr.aria-label]="label()"></canvas></div>`,
})
export class ChartView {
  readonly config = input.required<ChartConfiguration>();
  readonly label = input('Gráfica');
  private readonly canvas = viewChild.required<ElementRef<HTMLCanvasElement>>('canvas');
  private chart: Chart | undefined;

  constructor() {
    effect(() => {
      const config = this.config();
      const element = this.canvas().nativeElement;
      this.chart?.destroy();
      this.chart = new Chart(element, config);
    });
    inject(DestroyRef).onDestroy(() => this.chart?.destroy());
  }
}
