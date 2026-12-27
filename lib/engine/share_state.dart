import 'package:material_ui/material_ui.dart';

/// وضع الجهاز.
enum ShareMode { sender, receiver }

/// حالة التشغيل.
enum RunState { stopped, starting, running, error }

/// جهاز متصل بالمرسل.
@immutable
class ConnectedDevice {
  const ConnectedDevice({
    required this.name,
    required this.ip,
    required this.usedBytes,
    this.blocked = false,
    this.limitKbps = 0,
  });

  final String name;
  final String ip;
  final int usedBytes;
  final bool blocked;
  final int limitKbps;

  ConnectedDevice copyWith({bool? blocked, int? limitKbps}) => ConnectedDevice(
        name: name,
        ip: ip,
        usedBytes: usedBytes,
        blocked: blocked ?? this.blocked,
        limitKbps: limitKbps ?? this.limitKbps,
      );
}

/// حالة المشاركة الكاملة (مرسل). المحرك الأصلي يملؤها عبر القناة؛ هنا بيانات عرض حتى يُربط.
@immutable
class ShareState {
  const ShareState({
    this.mode = ShareMode.sender,
    this.run = RunState.running,
    this.ssid = 'DIRECT-wl-كرت',
    this.wifiPassword = '74291835',
    this.connectPassword = '12345678',
    this.ip = '192.168.49.1',
    this.httpPort = 8080,
    this.socksPort = 1080,
    this.pacPort = 8083,
    this.downBps = 2516582,
    this.upBps = 838860,
    this.devices = const [
      ConnectedDevice(name: 'جوال آية', ip: '192.168.49.23', usedBytes: 192937984),
      ConnectedDevice(name: 'آيفون محمد', ip: '192.168.49.41', usedBytes: 66060288),
    ],
    this.batteryOk = true,
  });

  final ShareMode mode;
  final RunState run;
  final String ssid;
  final String wifiPassword;
  final String connectPassword;
  final String ip;
  final int httpPort;
  final int socksPort;
  final int pacPort;
  final int downBps;
  final int upBps;
  final List<ConnectedDevice> devices;
  final bool batteryOk;

  String get pacUrl => 'http://$ip:$pacPort/proxy.pac';
  String get portalUrl => 'http://$ip:$pacPort/';

  /// محتوى QR لانضمام الآيفون للشبكة (معيار واي فاي القياسي).
  String get wifiQr => 'WIFI:T:WPA;S:$ssid;P:$wifiPassword;;';

  ShareState copyWith({
    ShareMode? mode,
    RunState? run,
    String? ssid,
    String? wifiPassword,
    String? connectPassword,
    List<ConnectedDevice>? devices,
  }) =>
      ShareState(
        mode: mode ?? this.mode,
        run: run ?? this.run,
        ssid: ssid ?? this.ssid,
        wifiPassword: wifiPassword ?? this.wifiPassword,
        connectPassword: connectPassword ?? this.connectPassword,
        ip: ip,
        httpPort: httpPort,
        socksPort: socksPort,
        pacPort: pacPort,
        downBps: downBps,
        upBps: upBps,
        devices: devices ?? this.devices,
        batteryOk: batteryOk,
      );
}

/// يدير حالة المشاركة. المرحلة الحالية: حالة محلية بعيّنة عرض.
/// المرحلة التالية: يستبدل الداخل باستدعاءات MethodChannel/EventChannel للمحرك الأصلي.
class ShareController extends ChangeNotifier {
  ShareState _state = const ShareState();
  ShareState get state => _state;

  void _set(ShareState s) {
    _state = s;
    notifyListeners();
  }

  void toggleShare() {
    final running = _state.run == RunState.running;
    _set(_state.copyWith(run: running ? RunState.stopped : RunState.running));
  }

  void setMode(ShareMode m) => _set(_state.copyWith(mode: m));

  void kick(String ip, bool blocked) {
    _set(_state.copyWith(
      devices: _state.devices.map((d) => d.ip == ip ? d.copyWith(blocked: blocked) : d).toList(),
    ));
  }

  void setLimit(String ip, int kbps) {
    _set(_state.copyWith(
      devices: _state.devices.map((d) => d.ip == ip ? d.copyWith(limitKbps: kbps) : d).toList(),
    ));
  }

  void saveNetwork({String? name, String? wifiPassword, String? connectPassword}) {
    _set(_state.copyWith(
      ssid: name == null || name.isEmpty ? _state.ssid : 'DIRECT-wl-$name',
      wifiPassword: wifiPassword,
      connectPassword: connectPassword,
    ));
  }
}

/// تنسيق السرعة بالعربي (أرقام تُعزل LTR في الواجهة).
String formatSpeed(int bps) {
  if (bps >= 1048576) return '${(bps / 1048576).toStringAsFixed(1)} م.ب/ث';
  return '${(bps / 1024).round()} ك.ب/ث';
}

String formatBytes(int b) {
  if (b >= 1048576) return '${(b / 1048576).toStringAsFixed(0)} م.ب';
  return '${(b / 1024).round()} ك.ب';
}
