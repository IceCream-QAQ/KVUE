const { h } = require('vue');

exports.BareAction = { props: ['variant', 'busy'], render() { return h('button'); } };
exports.NativeAction = { render() { return h('button'); } };
exports.NativeEditor = { render() { return h('input'); } };
exports.PasswordEditor = {
  props: ['modelValue'], emits: ['update:modelValue'],
  render() {
    return h('input', { value: this.modelValue,
      onInput: event => this.$emit('update:modelValue', event.target.value) });
  },
};
exports.CallbackAction = {
  props: ['onClick'],
  render() { return h('button', { onClick: e => this.onClick?.(e) }); },
};
exports.EmitAction = {
  emits: ['click'],
  render() { return h('button', { onClick: e => this.$emit('click', e) }); },
};
exports.ScalarEditor = {
  props: ['modelValue', 'width'], emits: ['update:modelValue'],
  render() { return h('button', { onClick: () => this.$emit('update:modelValue', 42) }); },
};
exports.MergedPicker = exports.TextPicker = exports.Picker = exports.LimitedPicker = exports.UntypedPicker = {
  props: ['entries', 'modelValue'], emits: ['update:modelValue'],
  setup(props, { emit, slots }) {
    return () => {
      if (!Array.isArray(props.entries)) throw Error('Expected an array');
      const entry = props.entries[0];
      return h('button', { onClick: () => emit('update:modelValue', entry.value) },
        entry && slots.item?.({ entry, value: entry.value }));
    };
  }
};
exports.People = exports.Grid = {
  props: ['rows', 'rowKey'],
  setup(props, { slots }) {
    return () => h('div', props.rows.map((row, index) => slots.cell?.({ row, index, value: row[props.rowKey] })));
  },
};
