import 'oklch.dart';

/// ألوان زوج [فاتح، داكن] لكل رمز.
class BrandTone {
  const BrandTone(this.light, this.dark);
  final Oklch light;
  final Oklch dark;
}

/// المكان الوحيد للاسم والألوان والعملة والوحدات والمستودع. عميل جديد = تعديل هذا الملف فقط.
/// هوية Share-Net — اتجاه «الكرت»: كهرماني على فحمي، خط Changa. انظر DESIGN.md.
class BrandConfig {
  const BrandConfig._();

  static const String appName = 'كرت نت';
  static const String githubRepo = 'Dev-saged/Share-Net';
  static const String currency = '₪';

  /// خط الهوية: Changa (مرفق في assets/fonts، معرّف في pubspec).
  static const String? fontFamily = 'Changa';

  static const List<String> enabledModules = ['items'];

  // كهرماني الهوية: فاتح = برونزي غامق (ليتباين على الكريم)، داكن = كهرماني ساطع.
  static const BrandTone primary = BrandTone(Oklch(0.46, 0.11, 75), Oklch(0.82, 0.14, 85));
  static const BrandTone onPrimary = BrandTone(Oklch(0.98, 0.01, 85), Oklch(0.17, 0.012, 265));
  static const BrandTone surface = BrandTone(Oklch(0.96, 0.012, 85), Oklch(0.185, 0.012, 265));
  static const BrandTone card = BrandTone(Oklch(0.99, 0.005, 85), Oklch(0.235, 0.012, 265));
  static const BrandTone ink = BrandTone(Oklch(0.24, 0.015, 265), Oklch(0.94, 0.012, 85));
  static const BrandTone mute = BrandTone(Oklch(0.44, 0.015, 265), Oklch(0.72, 0.012, 265));
  static const BrandTone line = BrandTone(Oklch(0.88, 0.01, 265), Oklch(0.30, 0.012, 265));
  static const BrandTone accent = BrandTone(Oklch(0.60, 0.14, 78), Oklch(0.83, 0.14, 85));
  static const BrandTone danger = BrandTone(Oklch(0.50, 0.19, 25), Oklch(0.74, 0.15, 25));
  static const BrandTone ok = BrandTone(Oklch(0.48, 0.12, 150), Oklch(0.78, 0.14, 150));
}
