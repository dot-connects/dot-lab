# plan v5: rewarded ads (어디댔어 1.5.0, vc21)

Operator decisions 2026-12-09. Mockup rounds: A/B/C ad spots → A; dice/hide → 2 (text chip);
dice button → rolling 3D cube (https://claude.ai/artifact/He6K3NC6kE7mbLvETPGqp6, variant 2).

## What shows an ad

Every ad has a confirm sheet first (bottom sheet: picture or icon, title, one line, orange
"광고 보고 …" button, 취소 text). Rewarded ad only; nothing at app start.

| Trigger | Free | Ad from | Sheet copy |
|---|---|---|---|
| Car shape | sedan, suv, hatch, van | any other shape, once per shape, unlocked forever | "<모양> 모양을 열까요? / 짧은 광고 하나 보면 이 모양을 계속 쓸 수 있어요." [광고 보고 열기] |
| Add car | 1st car (incl. onboarding) | 2nd car on | "두 번째 차를 추가할까요? / 짧은 광고 하나 보면 바로 추가돼요." [광고 보고 추가] |
| Invite family | inviting while the group has 1 member | group already has 2+ members (inviter only; accepting a join request counts as inviting) | "가족을 한 명 더 초대할까요? / 짧은 광고 하나 보면 초대 링크가 만들어져요." [광고 보고 초대] |
| Create group | 1st group | 2nd group on (joining a group never) | "새 그룹을 만들까요? / 짧은 광고 하나 보면 바로 만들어져요." [광고 보고 만들기] |

Colours are always free. The joiner never sees an ad.

## Car picker changes

- Locked shape: car image dimmed + grey, "잠긴 모양" badge in the middle; the screen's bottom
  button becomes "▶ 광고 보고 이 모양 열기" (orange) with "세단·SUV·해치백·밴은 바로 쓸 수 있어요" under it.
- Dice: random over all shapes (locked too) unless hiding is on. Button = a 3D cube (46dp) that
  rolls to a new face on tap.
- "잠긴 차 숨기기" text chip, card top-right. On: dark chip "잠긴 차 숨김", pager and dice skip
  locked shapes. Remembered in prefs.

## Ads plumbing

- ACT test period: Google's sample app id and rewarded test unit only (no real AdMob ids in the
  build). Real ids go in before production, AdMob account = ehdcks203 (the one that serves D:OT apps).
- Ad fails to load or the user closes early: no reward, sheet closes with a short message; no retry loop.
- Unlocked shapes stored locally (prefs), not synced.

## Built 2026-12-09 (vc21, 1.5.0)

- SDK: `play-services-ads-lite:23.6.0` (25.x needs Kotlin 2.3 metadata, app is on 2.0.21). Lite is marked
  deprecated since 2026-01; revisit (Next-Gen SDK) when the real AdMob unit goes in.
- Independent size/heat/battery review (Fable, 12-09): `DELAY_APP_MEASUREMENT_INIT` so widget/boot/Bluetooth/FCM
  process starts do no ads work; `OPTIMIZE_INITIALIZATION` + `OPTIMIZE_AD_LOADING` so the first tap does not block
  the main thread; lite SDK (full SDK kept ~99% of its classes through R8); picker reads the open-shape set once.
- `dev` build type = release code, minified, id `kr.dot.wherepark.dev` ("어디댔어 dev"), debug key: 7.8 MB APK
  for the operator's phone. Release AAB 8.7 MB.
- Emulator (play35, dev APK): locked shape, sheet, test ad to reward, unlock, hide chip, dice, 2nd-car sheet all
  checked. Invite / accept / 2nd-group sheets not run (need a real 2-member group on the live Worker).
