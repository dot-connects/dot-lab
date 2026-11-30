package kr.dot.wherepark.family

import org.junit.Assert.assertEquals
import org.junit.Test

class JosaTest {
    @Test fun hangulEndings() {
        assertEquals("남편이", josa("남편", "이", "가"))
        assertEquals("엄마가", josa("엄마", "이", "가"))
    }

    @Test fun latinAndDigitsReadAloud() {
        assertEquals("K8을", josa("K8", "을", "를"))      // 팔
        assertEquals("GV80을", josa("GV80", "을", "를"))  // 영
        assertEquals("아반떼 N이", josa("아반떼 N", "이", "가"))  // 엔
        assertEquals("SUV를", josa("SUV", "을", "를"))    // 브이
        assertEquals("SM5를", josa("SM5", "을", "를"))    // 오
    }
}
