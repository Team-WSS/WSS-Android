# 홈 첫 콘텐츠 표시 실험 재현

## 공개된 측정값 다시 계산하기

저장소 루트에서 Python 3.9 이상으로 실행한다. 표준 라이브러리만 사용하며 Android 기기와 SDK 없이 결과표와 그림을 재생성할 수 있다. 숫자 입력은 마지막 독립 세션의 `events.csv`와 `runs.csv`다. 전자는 기기 단조 시각(ns)을 보존하고, 후자는 실행 단계·블록·비교군·조건·판정을 연결한다. 실행 번호는 단계 안에서만 유일하므로 두 파일을 `stage + run`으로 결합한다. [이벤트](final-retry/events.csv) · [실행 기록](final-retry/runs.csv)

```sh
artifacts="$PWD/docs/performance/1018"
recorded="$artifacts/final-retry"
replay_dir="$(mktemp -d)"

python3 "$artifacts/analysis.py" "$recorded" --out "$replay_dir/analysis"
python3 "$artifacts/timeline.py" "$recorded" --out "$replay_dir/timeline.svg"
diff -r "$recorded/analysis" "$replay_dir/analysis"
cmp "$recorded/timeline.svg" "$replay_dir/timeline.svg"
```

주 지표는 `Application.onCreate()`에서 `super.onCreate()`를 호출한 직후(T1)부터 화면 안 첫 작품 제목·표지의 프레임 커밋까지의 시간이다. T0 지표는 실행 직전 기기 셸에서 읽은 시각과 앱 시계를 검증한 실행에만 산출한다. 군별 중앙값과 같은 블록 안에서 계산한 차이의 중앙값은 별도 열이다. A/A 변동 폭은 같은 B를 연속 실행한 네 쌍의 차이에서 구한다. 빠진 지표의 사유는 `metric-exclusions.csv`에 있다. [분석 코드](analysis.py) · [블록별 비교](final-retry/analysis/comparisons.csv) · [결측 사유](final-retry/analysis/metric-exclusions.csv)

[전체 실행 대장](execution-ledger.csv)은 앞선 시도의 실패·중단·미실행도 보존한다. 첫 점검판은 이미지 캐시 판정 결함으로 제외했다. 수정판의 A/A 중단과 다음 시도의 예열 실패도 각각 기록했다. 마지막 세션의 본 측정 36회만 A′·B·C 비교 표본에 들어간다. PR #974의 과거 실기기 집계는 별도로 인용했다. 당시 삭제된 원자료의 재계산은 이 명령의 범위 밖이다. [결과와 한계](report.md) · [PR #974](https://github.com/Team-WSS/WSS-Android/pull/974)

## 새 환경에서 APK 빌드하기

측정 기준 커밋은 `75772b453a6f59b855df558f2fc4b9b8b92908dd`다. 빌드에 쓴 환경은 Android Studio JBR 21, Android SDK 36, Gradle wrapper 8.13이다. `JAVA_HOME`은 JBR 루트, `ANDROID_HOME`은 플랫폼 36·빌드 도구·platform-tools를 설치한 SDK 루트를 가리키도록 설정한다. 아래 셸 블록들은 저장소 루트에서 시작한 같은 Bash 세션에서 순서대로 실행한다. [빌드 입력 생성기](prepare-build.py)

기록된 빌드는 `--offline`으로 실행했다. 같은 명령을 사용하려면 Gradle 배포본과 프로젝트의 플러그인·라이브러리가 로컬 Gradle 캐시에 있어야 한다. 처음 쓰는 환경에서는 저장소에 지정된 의존성을 내려받아 캐시를 먼저 준비한다. 디버그 빌드 설정에는 생성기가 만든 합성값만 사용한다.

```bash
set -euo pipefail
artifacts="$PWD/docs/performance/1018"
experiment_dir="$(mktemp -d)"
base_revision=75772b453a6f59b855df558f2fc4b9b8b92908dd
export ADB="$ANDROID_HOME/platform-tools/adb"
test -x "$JAVA_HOME/bin/java"
test -x "$ADB"

for variant in baseline bench
do
  mkdir "$experiment_dir/$variant"
  git archive "$base_revision" -- . \
    ':(exclude,glob)**/websoso_key_store/**' ':(exclude,glob)**/*.jks' \
    ':(exclude,glob)**/*.keystore' ':(exclude,glob)**/*.pem' ':(exclude,glob)**/*.key' \
    ':(exclude,glob)**/*.p12' ':(exclude,glob)**/*.pfx' ':(exclude,glob)**/.env*' \
    ':(exclude,glob)**/google-services.json' ':(exclude,glob)**/local.properties' \
    | tar -x -C "$experiment_dir/$variant"
  python3 "$artifacts/prepare-build.py" "$variant" "$experiment_dir/$variant" --sdk "$ANDROID_HOME"
done
(
  cd "$experiment_dir/baseline"
  ./gradlew --offline --no-configuration-cache --max-workers=4 :app:testDebugUnitTest \
    --tests 'com.into.websoso.ui.splash.SplashViewModelTest' \
    --tests 'com.into.websoso.ui.main.home.HomeStartupRequestTest' \
    --tests 'com.into.websoso.ui.main.home.HomeViewModelTest' \
    --tests 'com.into.websoso.ui.main.home.HomeSectionReleaseTest' \
    --tests 'com.into.websoso.ui.main.home.HomeSectionLoaderTest'
)
python3 "$artifacts/summarize-tests.py" "$experiment_dir/baseline" "$experiment_dir/test-results.json"

(
  cd "$experiment_dir/bench"
  git apply --check "$artifacts/instrumentation.patch"
  git apply "$artifacts/instrumentation.patch"
  mkdir -p app/src/main/assets
  cp "$artifacts/home1018.png" app/src/main/assets/
  ./gradlew --offline --no-configuration-cache --max-workers=2 :app:assembleDebug
)
```

테스트는 계측 패치를 적용하기 전 기준 코드에 **이미 있던 다섯 클래스의 66개 사례**다. 당시에는 모두 통과했고 실패·오류·건너뜀이 각각 0건이었다. XML 해시는 당시 결과 파일의 출처를 식별한다. 다시 실행하면 시각과 소요 시간 때문에 해시가 달라질 수 있으므로 사례 이름·개수·판정을 비교한다. [기존 테스트 결과](baseline-tests.json) · [결과 추출기](summarize-tests.py)

`instrumentation.patch`와 `home1018.png`를 함께 사용한다. 패치는 지연 후 합성 DTO를 반환하는 Repository, 앱 내 이미지 공급기, 세 비교군을 전환하는 플래그와 마커를 추가한다. 별도 파일인 320×480 PNG가 실제 표지 fixture다. 제품 코드·테스트 원본과 계측 APK는 각각 별도 사본에 둔다. [계측 패치](instrumentation.patch) · [고정 이미지](home1018.png)

## 새 측정 세션 수집하기

수집기는 `adb -e`로 연결되는 **단일 Pixel_7_Pro AVD(API 36, arm64-v8a)**를 사용한다. 새 환경에서는 전용 AVD에 설치하는 편이 재현하기 쉽다. AVD에서 `com.into.websoso.bench1018` 패키지가 이미 설치돼 있다면 `install -r`로 교체하려면 기존 APK와 서명이 같아야 한다. 다른 환경의 로컬 디버그 키로 새로 서명하면 같은 소스에서도 APK 해시가 달라질 수 있다. 명세의 APK SHA-256은 당시 측정한 설치본을 가리킨다. 새 실행에서는 새로 빌드한 APK 해시와 픽스처 해시를 별도로 기록한다. [원본 명세](final-retry/manifest.json)

```bash
apk="$experiment_dir/bench/app/build/outputs/apk/debug/app-debug.apk"
"$ADB" -e emu avd name
shasum -a 256 "$apk" "$artifacts/home1018.png"
"$ADB" -e install -r "$apk"
"$ADB" -e shell pm art dump com.into.websoso.bench1018
"$ADB" -e shell cmd package compile -m speed -f com.into.websoso.bench1018
"$ADB" -e shell pm art dump com.into.websoso.bench1018
```

원 세션에서 `speed` 요청은 성공했지만, 직전·직후 관측한 실제 기본 ABI 필터는 모두 `verify`(`reason=cmdline`)였다. 새 세션에서도 덤프로 확인한 필터를 기록한다. 첫 표지는 디스크 캐시를 예열한 고정 PNG이고, 각 실행은 force-stop으로 프로세스를 새로 시작한다. 인증은 합성 재발급과 로컬 세션 저장 경로를 사용한다. 콘텐츠 세 요청의 지연은 Repository에 주입하므로 콘텐츠 HTTP 전송은 0건이다. [환경 요약](final-retry/environment-summary.json) · [원본 명세](final-retry/manifest.json)

```bash
session="$experiment_dir/new-session"
python3 "$artifacts/capture.py" "$session" seed
python3 "$artifacts/capture.py" "$session" warmup
python3 "$artifacts/capture.py" "$session" aa
```

예열의 인증·fixture·이미지 캐시·마커 및 같은 세션의 A/A 네 쌍을 확인한 뒤 본 측정을 실행한다. 한 단계가 중단되면 그 시점까지의 원값과 사유를 보존한다. 느린 실행도 기록하고 이전 세션의 표본으로 결측을 채우지 않는다. [사전 계획](../1018-home-startup-plan.md) · [등록된 실행 순서](order.csv) · [수집기](capture.py)

```bash
python3 "$artifacts/capture.py" "$session" main
python3 "$artifacts/analysis.py" "$session" --out "$session/analysis"
python3 "$artifacts/timeline.py" "$session"
```

새로 측정한 시각은 호스트 부하, AVD 상태, ART 필터, 디스크 캐시와 렌더링 스케줄링에 영향을 받는다. 원 세션과 비교할 때는 새 세션의 실행별 값과 A/A 관측 폭을 함께 확인한다.
