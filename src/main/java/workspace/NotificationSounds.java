package workspace;

import javax.sound.sampled.*;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.function.Consumer;

/** One shared, bounded audio channel. Samples are loaded only when selected for playback. */
final class NotificationSounds {
    enum Category { SYSTEM("Системные"), INTERFACE("Интерфейс и навигация"), SETTINGS("Настройки и персонализация"), FILES("Файловый менеджер"), ACADEMIC("Академическая среда, календарь и заметки"), NETWORK("GitHub, сеть и загрузки"), CODE("Редактор кода и терминал"), DOCUMENTS("Документы и мультимедиа"), AUTOMATION("Автоматизация и резервирование");
        final String label; Category(String label){this.label=label;} public String toString(){return label;}
    }
    enum Variant { CLASSIC, SYNTHPOP, AMBIENT; public String toString(){return switch(this){case CLASSIC->"Classic";case SYNTHPOP->"Synthpop";case AMBIENT->"Ambient";};} }
    enum Event {
        STARTUP(Category.SYSTEM, "Запуск PW", 100, 3),
        SHUTDOWN(Category.SYSTEM, "Закрытие PW", 100, 3),
        NOTIFICATION(Category.SYSTEM, "Уведомление", 100, 2),
        OPERATION_SUCCESS(Category.SYSTEM, "Успешная операция", 100, 2),
        OPERATION_ERROR(Category.SYSTEM, "Ошибка операции", 100, 3),
        WARNING(Category.SYSTEM, "Предупреждение", 100, 3),
        OPERATION_CANCELLED(Category.SYSTEM, "Отмена операции", 0, 1),
        CONFIRMATION(Category.SYSTEM, "Запрос подтверждения", 0, 1),
        NAVIGATION(Category.INTERFACE, "Переключение раздела", 0, 1),
        PANEL_TOGGLE(Category.INTERFACE, "Раскрытие или скрытие панели", 0, 1),
        TAB_OPEN(Category.INTERFACE, "Открытие вкладки", 0, 1),
        TAB_CLOSE(Category.INTERFACE, "Закрытие вкладки", 0, 1),
        SETTING_TOGGLE(Category.SETTINGS, "Переключение параметра", 0, 1),
        SETTINGS_SAVED(Category.SETTINGS, "Сохранение настроек", 0, 1),
        THEME_APPLIED(Category.SETTINGS, "Применение новой темы", 0, 1),
        FOLDER_OPEN(Category.FILES, "Открытие папки", 0, 1),
        FILE_CREATED(Category.FILES, "Создание файла или папки", 0, 1),
        COPY(Category.FILES, "Копирование", 100, 2),
        MOVE(Category.FILES, "Перемещение", 0, 1),
        RENAME(Category.FILES, "Переименование", 0, 1),
        DELETE(Category.FILES, "Удаление", 100, 2),
        UNDO(Category.FILES, "Отмена или повтор действия", 0, 1),
        ARCHIVE(Category.FILES, "Завершение архивирования", 100, 2),
        EXTRACT(Category.FILES, "Завершение распаковки", 100, 2),
        FILE_SAVED(Category.FILES, "Сохранение файла", 0, 1),
        NEW_TASK(Category.ACADEMIC, "Новое задание", 100, 3),
        REMINDER(Category.ACADEMIC, "Напоминание или приближение срока", 100, 3),
        TASK_COMPLETED(Category.ACADEMIC, "Задание выполнено", 100, 2),
        SYNC_COMPLETE(Category.ACADEMIC, "Завершение синхронизации", 0, 1),
        NEW_GRADE(Category.ACADEMIC, "Новая оценка (без оценки её значения)", 100, 3),
        DOWNLOAD_START(Category.NETWORK, "Начало загрузки", 0, 1),
        DOWNLOAD_COMPLETE(Category.NETWORK, "Завершение загрузки", 100, 2),
        DOWNLOAD_ERROR(Category.NETWORK, "Ошибка загрузки", 100, 3),
        AUTH_SUCCESS(Category.NETWORK, "Успешная авторизация", 0, 1),
        CONNECTION_LOST(Category.NETWORK, "Потеря соединения", 100, 2),
        CONNECTION_RESTORED(Category.NETWORK, "Восстановление соединения", 0, 1),
        COMPILE_START(Category.CODE, "Начало компиляции", 0, 1),
        COMPILE_SUCCESS(Category.CODE, "Успешная компиляция", 100, 2),
        COMPILE_ERROR(Category.CODE, "Ошибка компиляции", 100, 3),
        RUN_START(Category.CODE, "Запуск программы", 0, 1),
        RUN_SUCCESS(Category.CODE, "Успешное завершение программы", 100, 2),
        RUN_ERROR(Category.CODE, "Аварийное завершение программы", 100, 3),
        RUN_STOP(Category.CODE, "Принудительная остановка процесса", 0, 1),
        TERMINAL_BELL(Category.CODE, "Звуковой сигнал терминала (BEL)", 100, 2),
        EXPORT_COMPLETE(Category.DOCUMENTS, "Завершение экспорта или конвертации", 100, 2),
        PLAYBACK_END(Category.DOCUMENTS, "Завершение воспроизведения", 0, 1),
        BACKUP_COMPLETE(Category.AUTOMATION, "Завершение резервного копирования", 100, 2),
        RESTORE_COMPLETE(Category.AUTOMATION, "Успешное восстановление данных", 100, 2),
        AUTOMATION_COMPLETE(Category.AUTOMATION, "Завершение автоматизации", 0, 1);
        static final Event DOWNLOAD=DOWNLOAD_COMPLETE, ERROR=OPERATION_ERROR;
        final Category category; final String label; final int defaultVolume,priority;
        Event(Category category,String label,int defaultVolume,int priority){this.category=category;this.label=label;this.defaultVolume=defaultVolume;this.priority=priority;}
        String id(){return name().toLowerCase(Locale.ROOT);} public String toString(){return label;}
    }
    static final SoundSettings SETTINGS=new SoundSettings(java.util.prefs.Preferences.userNodeForPackage(NotificationSounds.class));
    static final AudioFormat FORMAT=new AudioFormat(44100,16,2,true,false);
    private static final long MAX_BYTES=44100L*4*15;
    private static final Object LOCK=new Object();
    private static final EnumMap<Event,Long> last=new EnumMap<>(Event.class);
    private static Request playing,pending; private static Thread worker;
    private record Request(Event event,Variant variant,Path custom,double gain,boolean preview,Consumer<String> result){}
    private NotificationSounds(){}
    static InputStream resource(Event event,Variant variant)throws IOException{
        InputStream in=NotificationSounds.class.getResourceAsStream("/workspace/audio/"+variant.name().toLowerCase(Locale.ROOT)+"/"+event.id()+".wav");
        if(in==null)throw new IOException("Звуковой ресурс отсутствует: "+event.id());return in;
    }
    static byte[] read(InputStream raw)throws IOException,UnsupportedAudioFileException{
        try(var stream=new BufferedInputStream(raw);var audio=AudioSystem.getAudioInputStream(stream)){
            if(!audio.getFormat().matches(FORMAT)||audio.getFrameLength()<1||audio.getFrameLength()>MAX_BYTES/4)throw new IOException("Требуется WAV PCM 44100 Гц, 16 бит, стерео, до 15 секунд");
            byte[] data=audio.readNBytes((int)MAX_BYTES+4);if(data.length!=audio.getFrameLength()*4||data.length>MAX_BYTES)throw new IOException("Некорректная длина WAV");return data;
        }
    }
    static byte[] scaled(byte[] data,double volume){double gain=Double.isFinite(volume)?Math.clamp(volume,0,1):0;byte[] out=data.clone();for(int i=0;i<out.length;i+=2){short sample=(short)((out[i]&255)|(out[i+1]<<8));int v=(int)Math.round(sample*gain);out[i]=(byte)v;out[i+1]=(byte)(v>>8);}return out;}
    static void fire(Event event){submit(event,false,s->{});}
    static void preview(Event event,Consumer<String> result){submit(event,true,result);}
    static void play(Event event,double volume){enqueue(new Request(event,Variant.CLASSIC,null,volume,false,s->{}));}
    private static void submit(Event event,boolean preview,Consumer<String> result){double gain=SETTINGS.gain(event);if(gain<=0){result.accept("Звук отключён");return;}enqueue(new Request(event,SETTINGS.variant(event),SETTINGS.custom(event),gain,preview,result));}
    private static int priority(Request r){return r.event==Event.SHUTDOWN?6:r.preview?5:r.event.priority;}
    private static void enqueue(Request r){if(r.gain<=0)return;synchronized(LOCK){long now=System.nanoTime();if(!r.preview&&now-last.getOrDefault(r.event,now-1_000_000_000L)<350_000_000L)return;
        if(playing!=null&&priority(r)<priority(playing))return;
        if(pending!=null&&priority(r)<priority(pending))return;
        if(!r.preview&&playing!=null&&priority(r)==priority(playing)&&r.event.priority==1)return;
        last.put(r.event,now);pending=r;
        if(worker==null){worker=Thread.ofPlatform().name("pw-audio").daemon(false).unstarted(NotificationSounds::loop);worker.start();}
    }}
    static void silence(){synchronized(LOCK){pending=null;playing=null;}}
    private static boolean interrupted(Request r){synchronized(LOCK){return playing!=r||pending!=null&&(priority(pending)>priority(r)||pending.preview&&r.preview)||SETTINGS.gain(r.event)<=0;}}
    private static void loop(){while(true){Request r;synchronized(LOCK){r=pending;pending=null;playing=r;if(r==null){worker=null;return;}}
        try{byte[] data;try{data=read(r.custom==null?resource(r.event,r.variant):Files.newInputStream(r.custom));}catch(IOException|UnsupportedAudioFileException e){if(r.custom==null)throw e;data=read(resource(r.event,r.variant));}
            data=scaled(data,r.gain);try(SourceDataLine line=AudioSystem.getSourceDataLine(FORMAT)){line.open(FORMAT,4096);line.start();for(int offset=0;offset<data.length&&!interrupted(r);){int n=line.write(data,offset,Math.min(4096,data.length-offset));if(n<=0)break;offset+=n;}if(interrupted(r))line.flush();else line.drain();}
            r.result.accept(interrupted(r)?"Воспроизведение остановлено":"Воспроизведение завершено");
        }catch(Exception e){r.result.accept("Звук недоступен: "+Objects.toString(e.getMessage(),e.getClass().getSimpleName()));}
        synchronized(LOCK){if(playing==r)playing=null;}
    }}
}
