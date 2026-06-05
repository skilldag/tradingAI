/** 净值曲线 canvas 绘制（控制台 UC3 / 研究页共用） */
window.CrqEquityChart = {
  downsample(values, dates, maxPoints) {
    if (!values || values.length <= maxPoints) return { values, dates };
    const step = Math.ceil(values.length / maxPoints);
    const vOut = [];
    const dOut = [];
    for (let i = 0; i < values.length; i += step) {
      vOut.push(values[i]);
      if (dates && dates[i]) dOut.push(dates[i]);
    }
    const last = values.length - 1;
    if (vOut[vOut.length - 1] !== values[last]) {
      vOut.push(values[last]);
      if (dates) dOut.push(dates[last]);
    }
    return { values: vOut, dates: dOut };
  },

  draw(canvas, values, opts = {}) {
    const ctx = canvas.getContext("2d");
    const w = canvas.width;
    const h = canvas.height;
    const padL = 56;
    const padR = 12;
    const padT = 16;
    const padB = 28;
    ctx.clearRect(0, 0, w, h);
    if (!values || values.length < 2) {
      ctx.fillStyle = "#8b9cb3";
      ctx.font = "14px system-ui";
      ctx.fillText("无曲线数据", padL, h / 2);
      return;
    }
    const dates = opts.dates || null;
    const ds = this.downsample(values, dates, opts.maxPoints || 600);
    const vals = ds.values;
    const min = Math.min(...vals);
    const max = Math.max(...vals);
    const range = max - min || 1;
    const plotW = w - padL - padR;
    const plotH = h - padT - padB;

    const xAt = (i) => padL + (i / (vals.length - 1)) * plotW;
    const yAt = (v) => padT + plotH - ((v - min) / range) * plotH;

    ctx.strokeStyle = "#2a3548";
    ctx.lineWidth = 1;
    for (let i = 0; i <= 4; i++) {
      const y = padT + (plotH * i) / 4;
      ctx.beginPath();
      ctx.moveTo(padL, y);
      ctx.lineTo(w - padR, y);
      ctx.stroke();
      const val = max - (range * i) / 4;
      ctx.fillStyle = "#8b9cb3";
      ctx.font = "11px system-ui";
      ctx.textAlign = "right";
      ctx.fillText(formatY(val), padL - 6, y + 4);
    }

    ctx.strokeStyle = opts.color || "#3d8bfd";
    ctx.lineWidth = 2;
    ctx.beginPath();
    vals.forEach((v, i) => {
      if (i === 0) ctx.moveTo(xAt(i), yAt(v));
      else ctx.lineTo(xAt(i), yAt(v));
    });
    ctx.stroke();

    if (ds.dates && ds.dates.length >= 2) {
      ctx.fillStyle = "#8b9cb3";
      ctx.font = "10px system-ui";
      ctx.textAlign = "center";
      const idxs = [0, Math.floor((ds.dates.length - 1) / 2), ds.dates.length - 1];
      idxs.forEach((i) => {
        ctx.fillText(ds.dates[i].slice(0, 10), xAt(i), h - 6);
      });
    }

    if (opts.label) {
      ctx.fillStyle = "#e7ecf3";
      ctx.font = "12px system-ui";
      ctx.textAlign = "left";
      ctx.fillText(opts.label, padL, padT - 2);
    }
  },
};

function formatY(v) {
  if (v >= 1e6) return (v / 1e6).toFixed(1) + "M";
  if (v >= 1e4) return (v / 1e4).toFixed(1) + "万";
  return v.toFixed(0);
}
