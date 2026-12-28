import 'package:material_ui/material_ui.dart';

import '../../config/app_theme.dart';
import '../../engine/share_state.dart';
import '../icons/app_icons.dart';
import '../motion/motion.dart';
import '../motion/staggered.dart';
import '../widgets/bits.dart';
import 'iphone_sheet.dart';

// ألوان بطل الكرت ثابتة (هوية «الكرت»): فحمي + كهرماني، في الوضعين.
const _cardBg = Color(0xFF1B1E24);
const _amber = Color(0xFFEEBC4A);
const _cream = Color(0xFFEFEBE2);
const _dim = Color(0xFF8A8F98);
const _cardLine = Color(0xFF2D313A);

class HomeScreen extends StatefulWidget {
  const HomeScreen({super.key, required this.controller});
  final ShareController controller;

  @override
  State<HomeScreen> createState() => _HomeScreenState();
}

class _HomeScreenState extends State<HomeScreen> {
  bool _showPass = false;
  final TextEditingController _host = TextEditingController(text: '192.168.49.1');

  @override
  void dispose() {
    _host.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    return AnimatedBuilder(
      animation: widget.controller,
      builder: (context, _) {
        final s = widget.controller.state;
        final b = context.brand;
        final theme = Theme.of(context);
        final running = s.run == RunState.running;
        if (s.mode == ShareMode.receiver) return _receiverView(context, b);
        return ListView(
          padding: const EdgeInsets.fromLTRB(16, 12, 16, 28),
          children: [
            StaggeredEntrance(index: 0, child: _statusPill(running, b)),
            const SizedBox(height: 14),
            StaggeredEntrance(index: 1, child: _NetCard(state: s, showPass: _showPass, onEye: () => setState(() => _showPass = !_showPass))),
            const SizedBox(height: 14),
            StaggeredEntrance(index: 2, child: _speedRow(s, b, theme)),
            const SizedBox(height: 14),
            StaggeredEntrance(index: 3, child: _iphoneCard(context, s, b, theme)),
            const SizedBox(height: 14),
            StaggeredEntrance(index: 4, child: _devicesPreview(s, b, theme)),
            const SizedBox(height: 18),
            StaggeredEntrance(index: 5, child: _toggleButton(running)),
          ],
        );
      },
    );
  }

  Widget _receiverView(BuildContext context, BrandColors b) {
    final c = widget.controller;
    final on = c.receiverOn;
    final color = on ? const Color(0xFF6FD34A) : b.mute;
    return ListView(
      padding: const EdgeInsets.fromLTRB(16, 12, 16, 28),
      children: [
        Row(children: [
          Text('كرت نت', style: TextStyle(fontSize: 22, fontWeight: FontWeight.w700, color: b.accent)),
          const SizedBox(width: 10),
          Expanded(
            child: Align(
              alignment: AlignmentDirectional.centerEnd,
              child: Container(
                padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 6),
                decoration: BoxDecoration(color: color.withValues(alpha: 0.15), borderRadius: BorderRadius.circular(20)),
                child: Row(mainAxisSize: MainAxisSize.min, children: [
                  Container(width: 8, height: 8, decoration: BoxDecoration(color: color, shape: BoxShape.circle)),
                  const SizedBox(width: 7),
                  Text(on ? 'متصل · يستقبل' : 'غير متصل', style: TextStyle(fontSize: 12.5, fontWeight: FontWeight.w500, color: color)),
                ]),
              ),
            ),
          ),
        ]),
        const SizedBox(height: 14),
        Container(
          padding: const EdgeInsets.all(16),
          decoration: BoxDecoration(color: b.card, borderRadius: BorderRadius.circular(16), border: Border.all(color: b.line)),
          child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
            Text('استقبال الإنترنت', style: TextStyle(fontSize: 16, fontWeight: FontWeight.w700, color: b.ink)),
            const SizedBox(height: 6),
            Text('اتصل بشبكة المرسل (DIRECT-wl-…) من إعدادات الواي فاي، ثم اضغط اتصال ليمرّ كل الجهاز عبر المرسل.',
                style: TextStyle(fontSize: 13, height: 1.6, color: b.mute)),
            const SizedBox(height: 12),
            Text('عنوان المرسل', style: TextStyle(fontSize: 13, color: b.mute)),
            const SizedBox(height: 6),
            TextField(
              controller: _host,
              textDirection: TextDirection.ltr,
              decoration: InputDecoration(
                isDense: true,
                filled: true,
                fillColor: b.line.withValues(alpha: 0.25),
                border: OutlineInputBorder(borderRadius: BorderRadius.circular(12), borderSide: BorderSide(color: b.line)),
                enabledBorder: OutlineInputBorder(borderRadius: BorderRadius.circular(12), borderSide: BorderSide(color: b.line)),
                focusedBorder: OutlineInputBorder(borderRadius: BorderRadius.circular(12), borderSide: BorderSide(color: b.accent, width: 1.5)),
              ),
            ),
            if (c.receiverNeedsPermission)
              Padding(
                padding: const EdgeInsets.only(top: 10),
                child: Text('امنح إذن VPN من النظام ثم اضغط «اتصال» مرة أخرى.',
                    style: TextStyle(fontSize: 12.5, color: b.danger)),
              ),
          ]),
        ),
        const SizedBox(height: 16),
        PressScaleButton(
          onTap: () {
            Haptics.confirm(context);
            if (on) {
              c.stopReceiver();
            } else {
              c.startReceiver(host: _host.text.trim());
            }
          },
          child: Container(
            height: 50,
            alignment: Alignment.center,
            decoration: BoxDecoration(color: on ? const Color(0xFFB4442E) : _amber, borderRadius: BorderRadius.circular(15)),
            child: Row(mainAxisSize: MainAxisSize.min, children: [
              AppIcon(on ? AppIconData.stop : AppIconData.play, size: 22, color: on ? _cream : _cardBg),
              const SizedBox(width: 8),
              Text(on ? 'قطع الاتصال' : 'اتصال',
                  style: TextStyle(fontSize: 16, fontWeight: FontWeight.w700, color: on ? _cream : _cardBg)),
            ]),
          ),
        ),
        const SizedBox(height: 12),
        Text('ملاحظة: البروكسي يمرّر التصفّح والرسائل؛ بعض المكالمات والألعاب قد لا تعمل.',
            style: TextStyle(fontSize: 12, color: b.mute)),
      ],
    );
  }

  Widget _statusPill(bool running, BrandColors b) {
    final color = running ? const Color(0xFF6FD34A) : b.mute;
    final label = running ? 'المشاركة شغّالة · واي فاي فقط' : 'المشاركة متوقفة';
    return Row(
      children: [
        Text('كرت نت', style: TextStyle(fontSize: 22, fontWeight: FontWeight.w700, color: _amberFor(b))),
        const SizedBox(width: 10),
        Expanded(
          child: Align(
            alignment: AlignmentDirectional.centerEnd,
            child: Container(
              padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 6),
              decoration: BoxDecoration(color: color.withValues(alpha: 0.15), borderRadius: BorderRadius.circular(20)),
              child: Row(mainAxisSize: MainAxisSize.min, children: [
                Container(width: 8, height: 8, decoration: BoxDecoration(color: color, shape: BoxShape.circle)),
                const SizedBox(width: 7),
                Flexible(child: Text(label, maxLines: 1, overflow: TextOverflow.ellipsis, style: TextStyle(fontSize: 12.5, fontWeight: FontWeight.w500, color: color))),
              ]),
            ),
          ),
        ),
      ],
    );
  }

  Color _amberFor(BrandColors b) => b.accent;

  Widget _speedRow(ShareState s, BrandColors b, ThemeData theme) {
    Widget tile(String label, String value, Color valueColor) => Expanded(
          child: Container(
            padding: const EdgeInsets.symmetric(horizontal: 14, vertical: 12),
            decoration: BoxDecoration(color: b.card, borderRadius: BorderRadius.circular(14), border: Border.all(color: b.line)),
            child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
              Text(label, style: TextStyle(fontSize: 12, color: b.mute)),
              const SizedBox(height: 2),
              Ltr(value, style: TextStyle(fontSize: 17, fontWeight: FontWeight.w700, color: valueColor)),
            ]),
          ),
        );
    return Row(children: [
      tile('تنزيل', formatSpeed(s.downBps), const Color(0xFF3B8E2B)),
      const SizedBox(width: 10),
      tile('رفع', formatSpeed(s.upBps), b.ink),
    ]);
  }

  Widget _iphoneCard(BuildContext context, ShareState s, BrandColors b, ThemeData theme) {
    return InkWell(
      borderRadius: BorderRadius.circular(16),
      onTap: () => showIphoneSheet(context, s),
      child: Container(
        padding: const EdgeInsets.all(12),
        decoration: BoxDecoration(color: b.card, borderRadius: BorderRadius.circular(16), border: Border.all(color: b.line)),
        child: Row(children: [
          QrView(s.wifiQr, size: 58),
          const SizedBox(width: 12),
          Expanded(
            child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
              Text('مشاركة للآيفون', style: TextStyle(fontSize: 15, fontWeight: FontWeight.w700, color: b.ink)),
              const SizedBox(height: 2),
              Text('صوّر الرمز للاتصال، ثم اضبط البروكسي تلقائياً', style: TextStyle(fontSize: 12, color: b.mute)),
            ]),
          ),
          AppIcon(AppIconData.chevron, size: 20, color: b.mute),
        ]),
      ),
    );
  }

  Widget _devicesPreview(ShareState s, BrandColors b, ThemeData theme) {
    final live = s.devices.where((d) => !d.blocked).toList();
    return Container(
      decoration: BoxDecoration(color: b.card, borderRadius: BorderRadius.circular(16), border: Border.all(color: b.line)),
      padding: const EdgeInsets.symmetric(horizontal: 14),
      child: Column(children: [
        Padding(
          padding: const EdgeInsets.only(top: 12, bottom: 4),
          child: Row(children: [
            Text('الأجهزة المتصلة', style: TextStyle(fontSize: 13, color: b.mute)),
            const SizedBox(width: 6),
            Ltr('${live.length}', style: TextStyle(fontSize: 13, fontWeight: FontWeight.w700, color: b.ink)),
          ]),
        ),
        for (var i = 0; i < live.length; i++)
          Container(
            padding: const EdgeInsets.symmetric(vertical: 11),
            decoration: BoxDecoration(
              border: i == live.length - 1 ? null : Border(bottom: BorderSide(color: b.line)),
            ),
            child: Row(children: [
              Container(width: 9, height: 9, decoration: const BoxDecoration(color: Color(0xFF6FD34A), shape: BoxShape.circle)),
              const SizedBox(width: 10),
              Expanded(child: Text(live[i].name, style: TextStyle(fontSize: 14, color: b.ink))),
              Ltr(formatBytes(live[i].usedBytes), style: TextStyle(fontSize: 12, color: b.mute)),
            ]),
          ),
      ]),
    );
  }

  Widget _toggleButton(bool running) {
    return PressScaleButton(
      onTap: () {
        Haptics.confirm(context);
        widget.controller.toggleShare();
      },
      child: Container(
        height: 50,
        alignment: Alignment.center,
        decoration: BoxDecoration(
          color: running ? const Color(0xFFB4442E) : _amber,
          borderRadius: BorderRadius.circular(15),
        ),
        child: Row(mainAxisSize: MainAxisSize.min, children: [
          AppIcon(running ? AppIconData.stop : AppIconData.play, size: 22, color: running ? _cream : _cardBg),
          const SizedBox(width: 8),
          Text(running ? 'إيقاف المشاركة' : 'ابدأ المشاركة',
              style: TextStyle(fontSize: 16, fontWeight: FontWeight.w700, color: running ? _cream : _cardBg)),
        ]),
      ),
    );
  }
}

/// بطل «الكرت»: بطاقة فحمية بحافة مثقّبة تحمل اسم الشبكة + كلمة السر + QR.
class _NetCard extends StatelessWidget {
  const _NetCard({required this.state, required this.showPass, required this.onEye});
  final ShareState state;
  final bool showPass;
  final VoidCallback onEye;

  @override
  Widget build(BuildContext context) {
    final surface = Theme.of(context).scaffoldBackgroundColor;
    return Stack(children: [
      Container(
        padding: const EdgeInsets.fromLTRB(16, 16, 16, 16),
        decoration: BoxDecoration(color: _cardBg, borderRadius: BorderRadius.circular(18), border: Border.all(color: _cardLine)),
        child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
          Row(children: [
            Text('اسم الشبكة', style: TextStyle(fontSize: 12, color: _dim)),
            const Spacer(),
            Text('● كرت نت ●', style: TextStyle(fontSize: 11, color: _amber, letterSpacing: 1)),
          ]),
          const SizedBox(height: 2),
          Ltr(state.ssid, style: const TextStyle(fontSize: 18, fontWeight: FontWeight.w700, color: _cream)),
          const SizedBox(height: 18),
          Row(crossAxisAlignment: CrossAxisAlignment.end, children: [
            Expanded(
              child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
                Text('كلمة السر', style: TextStyle(fontSize: 12, color: _dim)),
                const SizedBox(height: 2),
                Row(children: [
                  Ltr(showPass ? state.wifiPassword : '••••••••',
                      style: const TextStyle(fontSize: 20, fontWeight: FontWeight.w700, color: _amber, letterSpacing: 2)),
                  const SizedBox(width: 10),
                  InkWell(
                    onTap: onEye,
                    child: AppIcon(showPass ? AppIconData.eyeOff : AppIconData.eye, size: 20, color: _dim),
                  ),
                ]),
              ]),
            ),
            QrView(state.wifiQr, size: 68),
          ]),
        ]),
      ),
      // ثقبا التذكرة (التوقيع): دائرتان بلون الخلفية على الحافتين.
      Positioned(right: -7, top: 54, child: _notch(surface)),
      Positioned(left: -7, top: 54, child: _notch(surface)),
    ]);
  }

  Widget _notch(Color c) =>
      Container(width: 14, height: 14, decoration: BoxDecoration(color: c, shape: BoxShape.circle));
}

/// زر بتأثير ضغط خفيف (يحترم إزالة الحركات).
class PressScaleButton extends StatefulWidget {
  const PressScaleButton({super.key, required this.child, required this.onTap});
  final Widget child;
  final VoidCallback onTap;

  @override
  State<PressScaleButton> createState() => _PressScaleButtonState();
}

class _PressScaleButtonState extends State<PressScaleButton> {
  double _s = 1;

  @override
  Widget build(BuildContext context) {
    final on = context.motionEnabled;
    return GestureDetector(
      onTapDown: (_) => on ? setState(() => _s = 0.97) : null,
      onTapUp: (_) => on ? setState(() => _s = 1) : null,
      onTapCancel: () => on ? setState(() => _s = 1) : null,
      onTap: widget.onTap,
      child: AnimatedScale(scale: _s, duration: MotionSpecs.press, child: widget.child),
    );
  }
}
