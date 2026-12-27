import 'package:material_ui/material_ui.dart';

import '../../config/app_theme.dart';
import '../../config/brand_config.dart';
import '../../engine/share_state.dart';
import '../motion/motion.dart';
import '../motion/staggered.dart';

class SettingsScreen extends StatefulWidget {
  const SettingsScreen({super.key, required this.controller});
  final ShareController controller;

  @override
  State<SettingsScreen> createState() => _SettingsScreenState();
}

class _SettingsScreenState extends State<SettingsScreen> {
  late final TextEditingController _name;
  late final TextEditingController _wifi;
  late final TextEditingController _conn;
  int _band = 0;

  @override
  void initState() {
    super.initState();
    final s = widget.controller.state;
    _name = TextEditingController(text: s.ssid.replaceFirst('DIRECT-wl-', ''));
    _wifi = TextEditingController(text: s.wifiPassword);
    _conn = TextEditingController(text: s.connectPassword);
  }

  @override
  void dispose() {
    _name.dispose();
    _wifi.dispose();
    _conn.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final b = context.brand;
    final s = widget.controller.state;
    return ListView(
      padding: const EdgeInsets.fromLTRB(16, 14, 16, 28),
      children: [
        StaggeredEntrance(
          index: 0,
          child: _section(b, 'وضع هذا الجهاز', _modeSeg(s, b)),
        ),
        StaggeredEntrance(
          index: 1,
          child: _section(b, 'الشبكة', Column(children: [
            _field(b, 'اسم الشبكة', _name, prefix: 'DIRECT-wl-'),
            const SizedBox(height: 12),
            _field(b, 'كلمة سر الواي فاي (8 إلى 63 حرفاً)', _wifi),
            const SizedBox(height: 12),
            _field(b, 'كلمة سر الاتصال للمستقبل', _conn),
            const SizedBox(height: 14),
            _label(b, 'نطاق التردد'),
            const SizedBox(height: 6),
            _bandSeg(b),
            const SizedBox(height: 16),
            _saveButton(b),
          ])),
        ),
        StaggeredEntrance(
          index: 2,
          child: _section(b, 'عن التطبيق', Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
            Text(BrandConfig.appName, style: TextStyle(fontSize: 16, fontWeight: FontWeight.w700, color: b.ink)),
            const SizedBox(height: 4),
            Text('مشاركة إنترنت قوية بلا روت — أندرويد وآيفون. ساجد العبادلة من غزة.',
                style: TextStyle(fontSize: 13, height: 1.6, color: b.mute)),
          ])),
        ),
      ],
    );
  }

  Widget _section(BrandColors b, String title, Widget child) => Container(
        margin: const EdgeInsets.only(bottom: 14),
        padding: const EdgeInsets.all(16),
        decoration: BoxDecoration(color: b.card, borderRadius: BorderRadius.circular(16), border: Border.all(color: b.line)),
        child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
          Text(title, style: TextStyle(fontSize: 15, fontWeight: FontWeight.w700, color: b.ink)),
          const SizedBox(height: 12),
          child,
        ]),
      );

  Widget _label(BrandColors b, String t) =>
      Align(alignment: Alignment.centerRight, child: Text(t, style: TextStyle(fontSize: 13, color: b.mute)));

  Widget _field(BrandColors b, String label, TextEditingController c, {String? prefix}) =>
      Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
        _label(b, label),
        const SizedBox(height: 6),
        TextField(
          controller: c,
          textDirection: TextDirection.ltr,
          decoration: InputDecoration(
            prefixText: prefix,
            isDense: true,
            filled: true,
            fillColor: b.line.withValues(alpha: 0.25),
            border: OutlineInputBorder(borderRadius: BorderRadius.circular(12), borderSide: BorderSide(color: b.line)),
            enabledBorder: OutlineInputBorder(borderRadius: BorderRadius.circular(12), borderSide: BorderSide(color: b.line)),
            focusedBorder: OutlineInputBorder(borderRadius: BorderRadius.circular(12), borderSide: BorderSide(color: b.accent, width: 1.5)),
          ),
        ),
      ]);

  Widget _modeSeg(ShareState s, BrandColors b) {
    Widget opt(ShareMode m, String label) {
      final on = s.mode == m;
      return Expanded(
        child: InkWell(
          borderRadius: BorderRadius.circular(10),
          onTap: () {
            Haptics.tick(context);
            widget.controller.setMode(m);
          },
          child: Container(
            padding: const EdgeInsets.symmetric(vertical: 11),
            alignment: Alignment.center,
            decoration: BoxDecoration(color: on ? b.accent : const Color(0x00000000), borderRadius: BorderRadius.circular(10)),
            child: Text(label,
                style: TextStyle(
                    fontSize: 14,
                    fontWeight: FontWeight.w700,
                    color: on ? const Color(0xFF15171C) : b.mute)),
          ),
        ),
      );
    }

    return Container(
      padding: const EdgeInsets.all(4),
      decoration: BoxDecoration(color: b.line.withValues(alpha: 0.3), borderRadius: BorderRadius.circular(12)),
      child: Row(children: [
        opt(ShareMode.sender, 'مرسل (عنده الواي فاي)'),
        opt(ShareMode.receiver, 'مستقبل'),
      ]),
    );
  }

  Widget _bandSeg(BrandColors b) {
    const labels = ['تلقائي', '2.4 غ.هـ', '5 غ.هـ'];
    return Container(
      padding: const EdgeInsets.all(4),
      decoration: BoxDecoration(color: b.line.withValues(alpha: 0.3), borderRadius: BorderRadius.circular(12)),
      child: Row(children: [
        for (var i = 0; i < labels.length; i++)
          Expanded(
            child: InkWell(
              borderRadius: BorderRadius.circular(10),
              onTap: () => setState(() => _band = i),
              child: Container(
                padding: const EdgeInsets.symmetric(vertical: 10),
                alignment: Alignment.center,
                decoration: BoxDecoration(color: _band == i ? b.accent : const Color(0x00000000), borderRadius: BorderRadius.circular(10)),
                child: Text(labels[i],
                    style: TextStyle(fontSize: 13, fontWeight: FontWeight.w700, color: _band == i ? const Color(0xFF15171C) : b.mute)),
              ),
            ),
          ),
      ]),
    );
  }

  Widget _saveButton(BrandColors b) => InkWell(
        borderRadius: BorderRadius.circular(13),
        onTap: () {
          Haptics.confirm(context);
          widget.controller.saveNetwork(
            name: _name.text.trim(),
            wifiPassword: _wifi.text,
            connectPassword: _conn.text,
          );
          ScaffoldMessenger.of(context).showSnackBar(const SnackBar(content: Text('تم حفظ الإعدادات')));
        },
        child: Container(
          height: 48,
          alignment: Alignment.center,
          decoration: BoxDecoration(color: b.accent, borderRadius: BorderRadius.circular(13)),
          child: const Text('حفظ الإعدادات',
              style: TextStyle(fontSize: 15, fontWeight: FontWeight.w700, color: Color(0xFF15171C))),
        ),
      );
}
