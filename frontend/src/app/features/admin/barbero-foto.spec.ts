import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { prepararNegocio } from '../../core/negocio/negocio-prueba';
import { BarberoFoto } from './barbero-foto';

describe('Foto del profesional en administración', () => {
  const perfil = { id: 2, nombre: 'Ficticio A', especialidad: 'Corte', activo: true };
  const recorte = new Blob(['recorte'], { type: 'image/jpeg' });
  let http: HttpTestingController;
  const cambiada = vi.fn();

  function preparar(foto?: string) {
    cambiada.mockClear();
    TestBed.configureTestingModule({
      imports: [BarberoFoto],
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    http = TestBed.inject(HttpTestingController);
    prepararNegocio('ADMIN');
    const fixture = TestBed.createComponent(BarberoFoto);
    fixture.componentRef.setInput('barbero', { ...perfil, foto });
    fixture.componentInstance.cambiada.subscribe(cambiada);
    fixture.detectChanges();
    return fixture;
  }
  function navegador(legible = true) {
    const cerrar = vi.fn();
    vi.stubGlobal(
      'createImageBitmap',
      legible
        ? vi.fn().mockResolvedValue({ width: 3000, height: 2000, close: cerrar })
        : vi.fn().mockRejectedValue(new Error('ilegible')),
    );
    const dibujar = vi.fn();
    vi.spyOn(HTMLCanvasElement.prototype, 'getContext').mockReturnValue({
      fillRect: vi.fn(),
      drawImage: dibujar,
    } as unknown as CanvasRenderingContext2D & GPUCanvasContext);
    vi.spyOn(HTMLCanvasElement.prototype, 'toBlob').mockImplementation((listo) => listo(recorte));
    return { cerrar, dibujar };
  }
  const entrada = (archivo?: File) =>
    ({ files: archivo ? [archivo] : [], value: 'C:/foto.png' }) as unknown as HTMLInputElement;
  const archivo = new File(['x'], 'foto.png', { type: 'image/png' });
  const texto = (f: ReturnType<typeof preparar>) => (f.nativeElement as HTMLElement).textContent;

  afterEach(() => {
    http.verify();
    vi.unstubAllGlobals();
    vi.restoreAllMocks();
  });

  it('recorta al centro en 4:5, envía el JPEG una vez y avisa del cambio', async () => {
    const { cerrar, dibujar } = navegador();
    const f = preparar();
    expect(texto(f)).toContain('Subir foto');
    expect(texto(f)).not.toContain('Quitar foto');
    const campo = entrada(archivo);
    const primera = f.componentInstance.elegir(campo);
    await f.componentInstance.elegir(entrada(archivo));
    await primera;
    expect(campo.value).toBe('');
    expect(dibujar.mock.calls[0].slice(1)).toEqual([700, 0, 1600, 2000, 0, 0, 720, 900]);
    expect(cerrar).toHaveBeenCalledTimes(1);
    const peticion = http.expectOne('/api/n/prueba/barberos/2/foto');
    expect(peticion.request.method).toBe('PUT');
    expect(peticion.request.headers.get('Content-Type')).toBe('image/jpeg');
    expect(peticion.request.body).toBe(recorte);
    expect(f.componentInstance.ocupado()).toBe(true);
    peticion.flush({ ...perfil, foto: '0123456789abcdef' });
    f.detectChanges();
    expect(f.componentInstance.ocupado()).toBe(false);
    expect(cambiada).toHaveBeenCalledTimes(1);
    expect(texto(f)).toContain('Cambiar foto');
    expect(texto(f)).toContain('Foto guardada.');
  });

  it('explica un archivo ilegible sin enviar nada y permite reintentar', async () => {
    navegador(false);
    const f = preparar();
    await f.componentInstance.elegir(entrada(archivo));
    f.detectChanges();
    expect(f.nativeElement.querySelector('[role=alert]')?.textContent).toContain(
      'No se pudo leer la imagen',
    );
    expect(f.componentInstance.ocupado()).toBe(false);
    await f.componentInstance.elegir(entrada());
  });

  it('muestra el motivo del servidor y conserva la foto anterior', async () => {
    navegador();
    const f = preparar('0123456789abcdef');
    await f.componentInstance.elegir(entrada(archivo));
    http
      .expectOne('/api/n/prueba/barberos/2/foto')
      .flush(
        { codigo: 'VALIDACION', detail: 'La foto no puede pesar más de 2 MB.' },
        { status: 400, statusText: 'Bad Request' },
      );
    f.detectChanges();
    expect(f.nativeElement.querySelector('[role=alert]')?.textContent).toContain('2 MB');
    expect(f.componentInstance.barbero().foto).toBe('0123456789abcdef');
    expect(cambiada).not.toHaveBeenCalled();
  });

  it('quita la foto y vuelve a las iniciales', () => {
    const f = preparar('0123456789abcdef');
    f.componentInstance.quitar();
    f.componentInstance.quitar();
    const peticion = http.expectOne('/api/n/prueba/barberos/2/foto');
    expect(peticion.request.method).toBe('DELETE');
    peticion.flush(perfil);
    f.detectChanges();
    expect(f.nativeElement.querySelector('app-retrato')?.textContent?.trim()).toBe('FA');
    expect(cambiada).toHaveBeenCalledTimes(1);
  });
});
