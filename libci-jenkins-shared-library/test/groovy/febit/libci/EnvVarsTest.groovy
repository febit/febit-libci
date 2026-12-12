package febit.libci

import org.febit.libci.engine.var.VarOrigin
import org.febit.libci.engine.var.VarsHeapImpl
import org.junit.jupiter.api.Test

import static org.assertj.core.api.Assertions.assertThat

class EnvVarsTest {

    @Test
    void exposesPlainVariables() {
        def heap = VarsHeapImpl.create()
        heap.direct(VarOrigin.DEFINED_JOB, 'PLAIN', 'v')

        assertThat(EnvVars.from(heap)).containsExactly('PLAIN=v')
    }

    @Test
    void sortsVariables() {
        def heap = VarsHeapImpl.create()
        heap.direct(VarOrigin.DEFINED_JOB, 'B', '2')
        heap.direct(VarOrigin.DEFINED_JOB, 'A', '1')

        assertThat(EnvVars.from(heap)).containsExactly('A=1', 'B=2')
    }

    @Test
    void skipsInternalVariables() {
        def heap = VarsHeapImpl.create()
        heap.direct(VarOrigin.CUSTOM, 'PLAIN', 'v')
        heap.direct(VarOrigin.CUSTOM, '__LIBCI_SECRET', 's')

        assertThat(EnvVars.from(heap)).containsExactly('PLAIN=v')
    }

    @Test
    void skipsRuntimeEnvVariables() {
        def heap = VarsHeapImpl.create()
        heap.direct(VarOrigin.RUNTIME_ENV, 'FROM_HOST', 'host')

        assertThat(EnvVars.from(heap)).isEmpty()
    }

    @Test
    void unsetsInternalRuntimeVariables() {
        def heap = VarsHeapImpl.create()
        heap.direct(VarOrigin.RUNTIME_ENV, '__LIBCI_RUNTIME', 'rt')

        assertThat(EnvVars.from(heap)).containsExactly('__LIBCI_RUNTIME=')
    }

    @Test
    void emptyHeapProducesNothing() {
        assertThat(EnvVars.from(VarsHeapImpl.create())).isEmpty()
    }
}
